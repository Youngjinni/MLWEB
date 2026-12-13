import os
import json
import urllib.error
import urllib.request
import numpy as np
from fastapi import FastAPI, HTTPException, Header
from pydantic import BaseModel
from typing import Optional, List
from jose import jwt, JWTError

app = FastAPI(title="ML Service")
JWT_SECRET = os.getenv("JWT_SECRET", "")
AUTH_SERVICE_URL = os.getenv("AUTH_SERVICE_URL", "http://authservice:8081")

def fetch_subscription(authorization: str) -> int:
    """authservice의 내 정보 API로 DB(ML_USER.SUBSC_YN)의 현재 구독 여부(0/1)를 받아옴."""
    # 토큰의 subscYn 클레임은 발급 시점 값이라 구독 해지·만료가 바로 반영되지 않아 매 요청 DB 기준으로 확인
    req = urllib.request.Request(f"{AUTH_SERVICE_URL}/auth/me", headers={"Authorization": authorization})
    try:
        with urllib.request.urlopen(req, timeout=3) as res:
            body = json.load(res)
    except urllib.error.HTTPError as e:
        if e.code == 401:
            raise HTTPException(status_code=401, detail="유효하지 않은 토큰입니다.")
        # 다른 오류를 403으로 넘기면 프런트가 구독 거절로 보고 결제 화면으로 보내므로 503으로 구분
        raise HTTPException(status_code=503, detail="구독 정보를 확인할 수 없습니다. 잠시 후 다시 시도해주세요.")
    except (urllib.error.URLError, TimeoutError, OSError):
        raise HTTPException(status_code=503, detail="구독 정보를 확인할 수 없습니다. 잠시 후 다시 시도해주세요.")
    except ValueError:
        raise HTTPException(status_code=502, detail="구독 정보 응답 형식이 올바르지 않습니다.")
    subsc = body.get("subscYn") if isinstance(body, dict) else None
    if type(subsc) is not int or subsc not in (0, 1):  # bool·실수 등 계약 밖 값은 구독 승인으로 보지 않음
        raise HTTPException(status_code=502, detail="구독 정보 응답 형식이 올바르지 않습니다.")
    return subsc

def verify_subscription(authorization: str) -> int:
    """Bearer 액세스 토큰을 검증하고, 구독자면 사용자 ID(sub)를 돌려줌."""
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Authorization 헤더가 없습니다.")
    token = authorization[7:]
    try:
        # authservice(JJWT)는 JWT_SECRET 길이에 따라 HS256/384/512 중 하나로 서명함
        payload = jwt.decode(token, JWT_SECRET, algorithms=["HS256", "HS384", "HS512"])
        user_id = int(payload["sub"])
    except (JWTError, KeyError, TypeError, ValueError):
        raise HTTPException(status_code=401, detail="유효하지 않은 토큰입니다.")
    if payload.get("type") != "access":
        raise HTTPException(status_code=401, detail="Access Token만 사용 가능합니다.")
    # 엔드포인트가 동기 함수(def)라 FastAPI 스레드풀에서 돌므로 urllib 동기 호출이 이벤트 루프를 막지 않음
    if fetch_subscription(authorization) != 1:
        raise HTTPException(status_code=403, detail="구독자만 이용 가능한 기능입니다.")
    return user_id

class LstmRequest(BaseModel):
    data: List[float]
    window_size: int = 10
    neurons: int = 64
    epochs: int = 50
    batch_size: int = 32
    learning_rate: float = 0.001
    optimizer: str = "adam"
    test_ratio: float = 0.2   # 검증 세트 비율

class RfRequest(BaseModel):
    data: List[float]
    window_size: int = 10
    n_estimators: int = 100
    max_depth: Optional[int] = 10
    min_samples_split: int = 2
    criterion: str = "squared_error"
    test_ratio: float = 0.2

class PredictionRow(BaseModel):
    index: int
    actual: float
    predicted: float
    diff: float          # 예측 오차
    diff_pct: float      # 오차율(%)
    direction_ok: bool   # 방향 일치 여부 (상승/하락)

def make_windows(data, window_size: int, test_ratio: float, as_sequence: bool):
    """슬라이딩 윈도우를 만들어 학습/검증으로 나눔. 프런트 prepareWindows(evaluate.js)와 같은 규칙.
    min/max는 학습 구간 값으로만 잡음(검증 구간 정보가 학습에 섞이지 않게). 검증 실제값은 원래 단위 그대로 돌려줌."""
    window_count = len(data) - window_size
    split = int(window_count * (1 - test_ratio))
    # 검증 구간이 2개 미만이면 방향 정확도 등을 계산할 수 없어 400 (test_ratio가 너무 작거나 범위 밖일 때)
    if window_size < 1 or split < 1 or window_count - split < 2:
        raise HTTPException(status_code=400, detail="데이터가 부족하거나 윈도우 크기·검증 비율이 맞지 않습니다.")
    train_part = data[:split + window_size]
    d_min, d_max = train_part.min(), train_part.max()
    scale = d_max - d_min if d_max != d_min else 1.0
    scaled = (data - d_min) / scale

    xs, ys = [], []
    for i in range(window_count):
        window = scaled[i:i + window_size]
        xs.append(window.reshape(-1, 1) if as_sequence else window)
        ys.append(scaled[i + window_size])
    xs, ys = np.array(xs), np.array(ys)
    return xs[:split], xs[split:], ys[:split], data[split + window_size:], split, d_min, scale

def prediction_rows(test_actual, test_preds, split: int) -> List[PredictionRow]:
    """표 표시용 행 (검증 세트 전체). 오차는 반올림 전 값으로 계산하고 표시만 소수 둘째 자리로 반올림"""
    rows = []
    for i in range(len(test_actual)):
        act, prd = float(test_actual[i]), float(test_preds[i])
        diff = prd - act
        dir_ok = False
        if i > 0:
            dir_ok = bool((test_actual[i] > test_actual[i-1]) == (test_preds[i] > test_preds[i-1]))
        rows.append(PredictionRow(
            index=split + i,
            actual=round(act, 2), predicted=round(prd, 2),
            diff=round(diff, 2), diff_pct=round(abs(diff) / (abs(act) + 1e-9) * 100, 2),
            direction_ok=dir_ok
        ))
    return rows

class MlResponse(BaseModel):
    # 학습 결과
    train_loss_history: List[float]
    train_final_loss: float

    # 검증 세트 결과
    test_predictions: List[PredictionRow]  # 검증 세트 행별 예측값
    test_mse: float
    test_mae: float
    test_rmse: float
    direction_accuracy: float   # 방향 정확도(%)
    accuracy: Optional[float]   # 추정 정확도(%) = max(0, 1 - RMSE / (전체 데이터 범위 + 1e-9)) × 100, 1e-9는 0으로 나누기 방지

    # 차트용
    train_chart: List[dict]     # 학습 세트 actual vs predicted
    test_chart:  List[dict]     # 검증 세트 actual vs predicted


# 학습은 오래 걸리는 동기 작업이라 async def가 아닌 def로 둠 → FastAPI가 스레드풀에서 실행해 다른 요청(health 등)이 줄 서지 않음
@app.post("/api/ml/lstm", response_model=MlResponse)
def run_lstm(req: LstmRequest, authorization: str = Header(None)):
    """서버 LSTM 학습 후 검증 세트 예측값·지표 반환."""
    verify_subscription(authorization)
    import tensorflow as tf

    data = np.array(req.data, dtype=np.float32)
    if len(data) < req.window_size + 10:
        raise HTTPException(status_code=400, detail="데이터가 부족합니다.")

    # min-max 정규화 (학습 구간 기준)
    X_train, X_test, y_train, test_actual, split, d_min, scale = make_windows(data, req.window_size, req.test_ratio, as_sequence=True)

    model = tf.keras.Sequential([
        tf.keras.layers.LSTM(req.neurons, input_shape=(req.window_size, 1)),
        tf.keras.layers.Dense(1)
    ])
    opt = tf.keras.optimizers.Adam(req.learning_rate) if req.optimizer.lower() == "adam" \
          else tf.keras.optimizers.SGD(req.learning_rate)
    model.compile(optimizer=opt, loss="mse")

    loss_history = []
    class LossCallback(tf.keras.callbacks.Callback):
        def on_epoch_end(self, epoch, logs=None):
            loss_history.append(float(logs.get("loss", 0)))

    model.fit(X_train, y_train, epochs=req.epochs,
              batch_size=req.batch_size, verbose=0, callbacks=[LossCallback()])

    train_preds_s = model.predict(X_train, verbose=0).flatten()
    train_preds   = train_preds_s * scale + d_min
    train_actual  = y_train * scale + d_min

    test_preds_s = model.predict(X_test, verbose=0).flatten()
    test_preds   = test_preds_s * scale + d_min

    test_mse  = float(np.mean((test_actual - test_preds) ** 2))
    test_mae  = float(np.mean(np.abs(test_actual - test_preds)))
    test_rmse = float(np.sqrt(test_mse))

    # 방향 정확도: 실제 변화 방향 vs 예측 변화 방향
    actual_dir = np.diff(test_actual) > 0
    pred_dir   = np.diff(test_preds)  > 0
    dir_acc    = float(np.mean(actual_dir == pred_dir) * 100) if len(actual_dir) > 0 else 0.0

    # 분모는 프런트와 같이 전체 구간 범위 (정규화 기준인 학습 구간 범위와 다름)
    accuracy = max(0.0, 1.0 - test_rmse / (float(data.max() - data.min()) + 1e-9)) * 100

    pred_rows = prediction_rows(test_actual, test_preds, split)

    return MlResponse(
        train_loss_history=loss_history,
        train_final_loss=loss_history[-1] if loss_history else 0.0,
        test_predictions=pred_rows,
        test_mse=round(test_mse, 6),
        test_mae=round(test_mae, 4),
        test_rmse=round(test_rmse, 4),
        direction_accuracy=round(dir_acc, 2),
        accuracy=round(accuracy, 2),
        train_chart=[{"index": i, "실제값": round(float(train_actual[i]),2), "예측값": round(float(train_preds[i]),2)} for i in range(len(train_actual))],
        test_chart= [{"index": split+i, "실제값": round(float(test_actual[i]),2), "예측값": round(float(test_preds[i]),2)} for i in range(len(test_actual))],
    )


@app.post("/api/ml/rf", response_model=MlResponse)
def run_rf(req: RfRequest, authorization: str = Header(None)):
    """서버 RandomForestRegressor 학습 후 검증 세트 예측값·지표 반환."""
    verify_subscription(authorization)
    from sklearn.ensemble import RandomForestRegressor
    from sklearn.metrics import mean_squared_error, mean_absolute_error

    data = np.array(req.data, dtype=np.float32)
    if len(data) < req.window_size + 10:
        raise HTTPException(status_code=400, detail="데이터가 부족합니다.")

    X_train, X_test, y_train, test_actual, split, d_min, scale = make_windows(data, req.window_size, req.test_ratio, as_sequence=False)

    model = RandomForestRegressor(
        n_estimators=req.n_estimators, max_depth=req.max_depth,
        min_samples_split=req.min_samples_split, criterion=req.criterion, n_jobs=-1
    )
    model.fit(X_train, y_train)

    train_preds_s = model.predict(X_train)
    test_preds_s  = model.predict(X_test)

    train_preds  = train_preds_s * scale + d_min
    test_preds   = test_preds_s  * scale + d_min
    train_actual = y_train * scale + d_min

    test_mse  = float(mean_squared_error(test_actual, test_preds))
    test_mae  = float(mean_absolute_error(test_actual, test_preds))
    test_rmse = float(np.sqrt(test_mse))
    train_mse = float(mean_squared_error(train_actual, train_preds))

    actual_dir = np.diff(test_actual) > 0
    pred_dir   = np.diff(test_preds)  > 0
    dir_acc    = float(np.mean(actual_dir == pred_dir) * 100) if len(actual_dir) > 0 else 0.0

    # 분모는 프런트와 같이 전체 구간 범위 (정규화 기준인 학습 구간 범위와 다름)
    accuracy = max(0.0, 1.0 - test_rmse / (float(data.max() - data.min()) + 1e-9)) * 100

    pred_rows = prediction_rows(test_actual, test_preds, split)

    return MlResponse(
        train_loss_history=[train_mse],  # RF는 epoch가 없어 학습 MSE 한 값만 보냄
        train_final_loss=train_mse,
        test_predictions=pred_rows,
        test_mse=round(test_mse, 6),
        test_mae=round(test_mae, 4),
        test_rmse=round(test_rmse, 4),
        direction_accuracy=round(dir_acc, 2),
        accuracy=round(accuracy, 2),
        train_chart=[{"index": i, "실제값": round(float(train_actual[i]),2), "예측값": round(float(train_preds[i]),2)} for i in range(len(train_actual))],
        test_chart= [{"index": split+i, "실제값": round(float(test_actual[i]),2), "예측값": round(float(test_preds[i]),2)} for i in range(len(test_actual))],
    )

@app.get("/health")
async def health():
    return {"status": "ok"}
