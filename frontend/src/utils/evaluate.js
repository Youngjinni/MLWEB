// 브라우저 모드(LSTM·RF) 공통: 파라미터 확인, 윈도우 만들기, 정규화, 검증 구간 채점

const round = (value, digits) => parseFloat(value.toFixed(digits));

// 큰 배열에서도 안전하게 (Math.min(...arr)는 인수 개수 한도에 걸릴 수 있음)
export const minMax = (values) => {
  let min = Infinity, max = -Infinity;
  for (const v of values) { if (v < min) min = v; if (v > max) max = v; }
  return { min, max };
};

// 숫자 파라미터가 비었거나 입력 범위를 벗어나면 그 항목의 라벨을 돌려줌
export const findInvalidParam = (controls, params) =>
  controls.find((c) => c.type === 'number' && !(params[c.key] >= c.min && params[c.key] <= c.max))?.label;

// 슬라이딩 윈도우 생성. min/max는 학습 구간 값으로만 잡음(검증 구간 정보가 학습에 섞이지 않게), yTest는 원래 단위로 둠
export const prepareWindows = (series, windowSize, testRatio) => {
  const windowCount = series.length - windowSize;
  const split = Math.floor(windowCount * (1 - testRatio));
  if (windowSize < 1 || split < 1 || windowCount - split < 2) {
    throw new Error('데이터가 부족하거나 윈도우 크기·검증 비율이 맞지 않습니다.');
  }
  const { min, max } = minMax(series.slice(0, split + windowSize));
  const range = max - min || 1;
  const scaled = series.map((v) => (v - min) / range);

  const xs = [], ys = [];
  for (let i = 0; i < windowCount; i++) {
    xs.push(scaled.slice(i, i + windowSize));
    ys.push(scaled[i + windowSize]);
  }
  return {
    split,
    xTrain: xs.slice(0, split), yTrain: ys.slice(0, split),
    xTest: xs.slice(split), yTest: series.slice(split + windowSize),
    unscale: (v) => v * range + min,
  };
};

const sameDirection = (actuals, preds, i) => (actuals[i] > actuals[i - 1]) === (preds[i] > preds[i - 1]);

// 표·차트용 행 (표시만 소수 둘째 자리로 반올림)
export const buildPredictionRows = (actuals, preds, startIndex) =>
  actuals.map((actual, i) => {
    const diff = preds[i] - actual;
    return {
      index: startIndex + i,
      actual: round(actual, 2),
      predicted: round(preds[i], 2),
      diff: round(diff, 2),
      diff_pct: round(Math.abs(diff) / (Math.abs(actual) + 1e-9) * 100, 2),
      direction_ok: i > 0 && sameDirection(actuals, preds, i),
    };
  });

// 지표는 반올림 전 원래 단위 값으로 계산. raw는 결과 저장용(반올림 안 함)
export const computeMetrics = (actuals, preds, dataRange, trainSize) => {
  const n = actuals.length;
  const diffs = actuals.map((a, i) => preds[i] - a);
  const mse = diffs.reduce((s, d) => s + d ** 2, 0) / n;
  const mae = diffs.reduce((s, d) => s + Math.abs(d), 0) / n;
  const rmse = Math.sqrt(mse);
  const hits = actuals.filter((_, i) => i > 0 && sameDirection(actuals, preds, i)).length;
  const dirAcc = hits / (n - 1) * 100;
  const accuracy = Math.max(0, 1 - rmse / (dataRange + 1e-9)) * 100;
  return {
    metrics: {
      mse: round(mse, 6), mae: round(mae, 4), rmse: round(rmse, 4),
      dirAcc: round(dirAcc, 2), accuracy: round(accuracy, 2),
      trainSize, testSize: n,
    },
    raw: { mse, dirAcc, accuracy },
  };
};
