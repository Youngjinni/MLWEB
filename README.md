# ML Web

LSTM이랑 Random Forest로 시계열/회귀 예측을 웹에서 바로 돌려볼 수 있게 만든 서비스입니다. 비구독자는 브라우저(TensorFlow.js)로, 구독자는 서버 자원으로 분석을 실행합니다.

Spring Boot MSA로 백엔드를 나눠서 작업해봤고, 결제는 토스페이먼츠 빌링키 방식으로 매월 자동결제가 되도록 구현했습니다.

## 왜 만들었나

ML 분석을 해보려면 보통 Python 환경 세팅하고, 라이브러리 깔고, 코드 짜는 과정이 필요한데 그게 생각보다 진입장벽이 높다고 느꼈습니다. 그래서 그냥 CSV 파일 하나 올리면 바로 LSTM이든 RF든 돌려볼 수 있는 웹 서비스를 만들어보고 싶었습니다.

구독 모델을 넣은 건 단순 토이 프로젝트로 끝내지 않고 실제 SaaS처럼 결제/구독 로직까지 한번 다뤄보고 싶어서였습니다.

## 스크린샷

 - 초기 테스트 화면
<img width="1887" height="367" alt="스크린샷 2026-05-11 180035" src="https://github.com/user-attachments/assets/7d943006-457d-4cfd-9383-6c63cf40a56e" />

 - 메인 화면
<img width="1140" height="538" alt="스크린샷 2026-06-14 213327" src="https://github.com/user-attachments/assets/dbcddad8-503f-4b21-bcc6-046facca22c8" />
 - 분석 화면
<img width="1161" height="739" alt="스크린샷 2026-04-30 163114" src="https://github.com/user-attachments/assets/d0456e45-7c4f-48cb-afd0-fab05d5e327a" />

## 기술 스택

**Frontend**
- React 19, React Router
- TensorFlow.js (브라우저에서 직접 LSTM/RF 학습)
- Recharts, axios

**Backend**
- Spring Boot 3.4 / Java 21
- Spring Cloud Gateway
- Spring Security, JWT (JJWT)
- Python FastAPI (서버사이드 ML 연산)

**Infra**
- Oracle XE 21c
- Redis (Refresh Token 저장)
- Docker / Docker Compose
- GitHub Actions (authservice 이미지를 Docker Hub에 올리고 OCI 서버에 배포하는 워크플로. 지금은 서버를 내려서 수동 실행으로만 남겨 둠)

**결제**
- Toss Payments 빌링 API

## 구조

마이크로서비스로 나눴습니다. 처음엔 모놀리식으로 가려다가 머신러닝은 분석에 시간이 오래 걸리니, 다른 서비스에서 장애가 나더라도 지속적으로 서비스할 수 있도록 하기 위해 계획을 변경했습니다.

```
사용자 → nginx(80) → Gateway(8080) → 각 서비스
                                        ├── authservice (8081)
                                        ├── communityservice (8082)
                                        ├── lstmanalysis (8083)
                                        ├── rfanalysis (8084)
                                        ├── mlservice (8085, Python)
                                        └── paymentservice (8086)
```

서비스끼리는 Docker 내부 네트워크(`mlweb-net`)로 통신합니다. DB랑 Redis 포트는 `127.0.0.1`에만 열어서 로컬에서 SQL 툴이나 redis-cli로 붙는 것만 되고 외부에서는 접근 못 하게 했습니다.

## 주요 기능

- LSTM / Random Forest 분석 (브라우저 모드, 서버 모드 둘 다 지원)
- 분석 결과 Train/Test Split 해서 검증 세트 기준으로 RMSE, MAE, 방향 정확도까지 같이 보여줌
- JWT Access/Refresh Token 구조, Refresh Token은 Redis에서 관리하고 Rotation 적용
- 토스페이먼츠 빌링키 발급 → 매월 1일 오전 9시(KST) 자동결제 스케줄러
- 커뮤니티 게시판 (분석 결과 공유용으로 생각하고 만들었습니다)

## 설계하면서 고민했던 부분들

**분석을 브라우저에서 돌린 이유**

무료 사용자의 분석은 브라우저(TensorFlow.js)에서 돌려서, 사용자가 늘어도 서버 연산 비용이 같이 늘지 않게 했습니다. 클라우드 서버는 쓴 만큼 과금되는데, LSTM 학습처럼 무거운 계산을 전부 서버에서 받으면 부하가 곧 비용이 되기 때문입니다. 서버 자원은 구독자 분석에만 씁니다.

업로드한 데이터가 서버로 전송되지 않는 것도 장점입니다. 브라우저 모드에서 서버에 저장되는 건 파라미터, 파일 이름, 결과 지표뿐이고 원본 데이터는 브라우저 밖으로 나가지 않습니다.

**FK를 안 건 이유**

Oracle에서 FK를 걸면 부모 레코드 변경 시 자식 테이블까지 락이 전파되는 문제가 있어서, 동시 요청이 많아지면 데드락 위험이 커진다고 판단했습니다. 그래서 참조 무결성은 애플리케이션 레이어에서 처리하고 DB 레벨 FK는 안 걸었습니다.

다만 이 락 전파는 주로 FK 컬럼에 인덱스가 없을 때 생기는 문제라, FK를 걸고 FK 컬럼에 인덱스를 두는 방식과 비교해 보는 걸 다음 작업으로 남겨뒀습니다. 무결성을 애플리케이션에서만 지키면 부모 없이 남는 데이터(고아 데이터)가 생길 수 있다는 점도 알고 있습니다.

**PK는 currentTimeMillis()로**

지금은 `System.currentTimeMillis()`로 PK를 생성하고 있는데, 동시 요청 시 중복 가능성이 있다는 걸 알고 있습니다. Oracle SEQUENCE로 바꾸는 걸 다음 작업으로 남겨뒀습니다.

**Refresh Token을 왜 Redis에**

처음엔 DB 테이블(`ML_USER_TOKEN`)에 저장하려고 했는데, TTL 만료 처리를 위해 별도 스케줄러를 돌려야 하는 게 비효율적이라고 느꼈습니다. Redis는 키에 TTL을 걸어두면 자동으로 만료/삭제되니까 이쪽으로 바꿨습니다. (테이블은 코드에 흔적이 남아있는데 지금은 안 쓰입니다)

**브라우저 모드 RF는 진짜 RF가 아님**

서버 모드는 scikit-learn으로 실제 RandomForestRegressor를 돌리지만, 브라우저는 TensorFlow.js만 쓸 수 있어서 Dense 신경망으로 비슷하게 근사했습니다. 엄밀하게는 RF가 아니라서 이 부분은 README에도 명시해두는 게 맞다고 생각했습니다.

## 로컬 실행

```bash
git clone https://github.com/Youngjinni/MLWEB.git
cd MLWEB

# .env 파일 생성 후 비밀번호·키 값 채우기
cp .env.example .env

docker compose up --build -d
```

Oracle 데이터(`oracle-data/`)와 Redis 데이터(`redis-data/`)는 커밋하지 않고, 컨테이너를 처음 띄울 때 새로 만들어집니다. Oracle XE가 초기 기동에 시간이 좀 걸립니다 (2~3분 정도). `docker compose ps`로 전체 컨테이너 Up 상태 확인하면 됩니다.

## 변경 이력

**2026-12-10 · README대로 실행하면 로그인이 안 되던 문제 수정**

`gvenzl/oracle-xe` 이미지는 앱 계정(`APP_USER`)을 플러거블 DB인 `XEPDB1`에 만드는데, 서비스들은 SID `XE`로 접속하고 있어서 `ORA-01017`이 났습니다. 서비스 5개의 `DB_URL`을 `XEPDB1`로 바꿨고, DB 데이터를 비운 상태에서 처음부터 띄워 가입·로그인까지 확인했습니다.

**2026-12-10 · 브라우저 LSTM에 Min-Max 정규화 추가**

원래 값을 그대로 학습하고 있어서, 주가처럼 숫자가 큰 데이터는 학습이 거의 안 됐습니다. 학습 구간의 최소·최대값으로만 정규화하고(검증 데이터가 스케일에 섞이지 않게), 예측값은 원래 단위로 되돌리도록 고쳤습니다.

- 삼성전자 종가 486일, 같은 파라미터 기준 검증 세트 MAE: 약 233,000원 → 약 12,000~13,000원 (가중치 초기값에 따라 실행마다 조금 다름)

**2026-12-10 · 브라우저 분석의 텐서 메모리 해제**

TensorFlow.js 텐서는 브라우저 그래픽 메모리(WebGL)에 올라가고 자바스크립트 GC가 치워 주지 않아서 `dispose()`로 직접 해제해야 합니다. 그런데 예측 결과 텐서를 해제하지 않았고, `compile`에 optimizer 객체를 직접 넘겨서 `model.dispose()`로는 Adam 내부 변수가 지워지지 않았습니다. 해제 코드도 결과 저장 뒤에 있어서, 저장이 실패하면 전부 남았습니다.

만든 텐서를 모아 `finally`에서 optimizer까지 해제하도록 LSTM·RF 화면을 고쳤습니다.

- LSTM 분석 10회 반복 후 남은 텐서(`tf.memory()`): 140개(약 1.4MB) → 0개
- 결과 저장 API가 실패한 경우에도 0개로 확인
- 위 수치는 이 수정 직후(아래 화면 정리 전) 코드로 잰 값이고, 화면 정리 후에도 같은 방식(만든 텐서·optimizer를 모아 `finally`에서 해제)을 유지했습니다

**2026-12-10 · 분석 화면 정리와 CSV 읽기 수정**

LSTM·RF 화면에 거의 똑같이 복사돼 있던 업로드·파라미터·결과 표를 공통 컴포넌트로 합치고, 인라인 스타일은 CSS로 옮겼습니다. CSV는 첫 번째 열만 읽고 있어서 날짜 열이 앞에 있으면 날짜를 숫자로 읽었는데, 이제 종가(close) 열을 찾아 쓰고 최근 날짜가 위에 있는 인베스팅닷컴 형식은 과거부터 순서대로 읽습니다.

- 브라우저 LSTM이 Optimizer 선택(sgd)을 무시하던 문제, 브라우저 RF가 검증 구간까지 포함해 정규화하던 문제 수정
- 데이터 읽기·지표 계산 테스트 추가(Jest 11개)

## 회고

MSA로 쪼개놓고 보니 서비스 간 JWT 검증 로직이 중복되는 게 마음에 좀 걸렸습니다. commonmodule로 공유는 했지만, 다음엔 인증을 Gateway 레벨에서 한 번에 처리하는 구조도 고민해볼 것 같습니다.

토스 결제 연동은 처음 해봤는데 빌링키 발급/자동결제 흐름 자체는 문서가 잘 되어 있어서 생각보다 어렵지 않았습니다. 다만 결제 실패 케이스(카드 한도, 만료 등)를 다양하게 테스트해보진 못한 게 아쉬운 부분입니다.

## 조원
김영진(백엔드 및 데이터베이스, 팀장), 조병현(프론트엔드), 최지은(기획 및 디자인)
