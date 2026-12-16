# ML Web

[![CI](https://github.com/Youngjinni/MLWEB/actions/workflows/ci.yml/badge.svg)](https://github.com/Youngjinni/MLWEB/actions/workflows/ci.yml)

> **한눈에 보기**
> - CSV를 올리면 LSTM·Random Forest 예측을 웹에서 바로 돌려 보는 구독형 서비스 (3인 팀 프로젝트). 구독자는 서버(TensorFlow·scikit-learn), 비구독자는 브라우저(TensorFlow.js, RF는 신경망으로 근사)에서 실행
> - Spring Boot MSA 6개 + FastAPI, Oracle·Redis, JWT 토큰 회전, 토스페이먼츠 월 자동결제
> - **내 역할: 팀장, 백엔드·데이터베이스 담당** (서비스 설계·구현, 테이블 설계, 결제·인증)
> - 완성 후에도 AI 도구로 점검하며 버그를 찾아 고쳤습니다: 동시 요청·접근 제어·결제 실패 처리를 수정 전후로 비교해 확인 → [변경 이력](#변경-이력)

LSTM이랑 Random Forest로 시계열/회귀 예측을 웹에서 바로 돌려볼 수 있게 만든 서비스입니다. 비구독자는 브라우저(TensorFlow.js)로, 구독자는 서버 자원으로 분석을 실행합니다.

Spring Boot MSA로 백엔드를 나눠서 작업해봤고, 결제는 토스페이먼츠 빌링키 방식으로 매월 자동결제가 되도록 구현했습니다.

## 왜 만들었나

ML 분석을 해보려면 보통 Python 환경 세팅하고, 라이브러리 깔고, 코드 짜는 과정이 필요한데 그게 생각보다 진입장벽이 높다고 느꼈습니다. 그래서 그냥 CSV 파일 하나 올리면 바로 LSTM이든 RF든 돌려볼 수 있는 웹 서비스를 만들어보고 싶었습니다.

구독 모델을 넣은 건 단순 토이 프로젝트로 끝내지 않고 실제 SaaS처럼 결제/구독 로직까지 한번 다뤄보고 싶어서였습니다.

## 스크린샷

2026-12-14 버그 수정 반영 뒤 로컬 데모(Docker Compose)에서 찍은 화면입니다.

- 브라우저 모드 LSTM 분석 시연 (CSV 업로드 → 학습 → 결과, 1.5배속)

![LSTM 분석 시연](docs/images/demo-lstm.gif)

| 메인 화면 | 구독(토스페이먼츠 자동결제) |
|---|---|
| ![메인 화면](docs/images/home.png) | ![구독 화면](docs/images/payment.png) |

| LSTM 분석 결과 | LSTM 학습 곡선·검증 구간 예측 |
|---|---|
| ![LSTM 분석 결과](docs/images/lstm-result.png) | ![LSTM 차트](docs/images/lstm-chart.png) |

| Random Forest 분석 결과 (브라우저 근사) | 커뮤니티 |
|---|---|
| ![RF 분석 결과](docs/images/rf-result.png) | ![커뮤니티](docs/images/community.png) |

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
- GitHub Actions: master 푸시·PR마다 프론트 테스트·백엔드 빌드 자동 실행(CI) / 배포 워크플로(authservice 이미지를 Docker Hub에 올리고 OCI 서버에 배포. 서버를 내린 뒤로는 수동 실행만 남겨 둠)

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

다만 이 락 전파는 주로 FK 컬럼에 인덱스가 없을 때 생기는 문제입니다. 따로 [실험해 보니](https://github.com/Youngjinni/dba-experience/blob/main/FK%20%EC%9D%B8%EB%8D%B1%EC%8A%A4%20%EB%9D%BD%20%EC%8B%A4%EC%8A%B5.md) 인덱스가 없을 때는 게시글 삭제가 다른 글의 댓글 수정이 끝날 때까지 약 9.6초 기다렸고, 인덱스를 만든 뒤에는 0.01초 안에 끝났습니다. 그래서 다시 설계한다면 FK를 걸고 FK 컬럼 인덱스도 함께 만들겠습니다(지금 코드와 테이블에는 아직 반영하지 않았습니다). 무결성을 애플리케이션에서만 지키면 부모 없이 남는 데이터(고아 데이터)가 생길 수 있다는 점도 알고 있습니다.

**PK는 currentTimeMillis()로**

지금은 `System.currentTimeMillis()`로 PK를 생성하고 있는데, 동시 요청 시 중복 가능성이 있다는 걸 알고 있습니다. Oracle SEQUENCE로 바꾸는 걸 다음 작업으로 남겨뒀습니다.

**Refresh Token을 왜 Redis에**

처음엔 DB 테이블(`ML_USER_TOKEN`)에 저장하려고 했는데, TTL 만료 처리를 위해 별도 스케줄러를 돌려야 하는 게 비효율적이라고 느꼈습니다. Redis는 키에 TTL을 걸어두면 자동으로 만료/삭제되니까 이쪽으로 바꿨습니다. (테이블은 코드에 흔적이 남아있는데 지금은 안 쓰입니다)

**브라우저 모드 RF는 진짜 RF가 아님**

서버 모드는 scikit-learn으로 실제 RandomForestRegressor를 돌리지만, 브라우저는 TensorFlow.js만 쓸 수 있어서 Dense 신경망으로 비슷하게 근사했습니다. 엄밀하게는 RF가 아니라서 이 부분은 README에도 명시해두는 게 맞다고 생각했습니다.

## DB 설계

테이블 9개, FK 없이 애플리케이션에서 관계를 관리합니다.
- [ERD와 설계 메모](docs/db/ERD.md): 좋아요 중복·동시성, 구독 확인, PK 생성, 앞으로 필요한 인덱스
- [schema.sql](docs/db/schema.sql): 데모 DB에서 조회한 실제 테이블 정의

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

완성한 뒤 고친 것 중 중요한 세 가지입니다. 나머지는 커밋 기록에 있습니다.

**좋아요가 끝없이 올라가던 문제 (2026-12-11)**

누가 눌렀는지 확인하지 않아서 한 계정이 계속 누르면 개수가 계속 올라갔습니다. 누른 기록을 남겨 다시 누르면 취소되게 했고, 동시에 눌러도 개수가 맞도록 게시글 행을 잠갔습니다.

**구독을 해지해도 서버 분석이 되던 문제 (2026-12-11)**

로그인할 때 받은 토큰만 보고 구독자인지 판단해서, 해지한 뒤에도 토큰이 만료될 때까지 쓸 수 있었습니다. 분석을 요청할 때마다 DB의 구독 여부를 확인하도록 바꿨습니다.

**결제가 실패하면 기록도 사라지던 문제 (2026-12-12)**

결제와 기록 저장이 한 트랜잭션이라 실패하면 실패 기록까지 롤백됐습니다. 토스 요청을 트랜잭션 밖으로 빼고 성공과 실패를 따로 저장하게 했습니다. 실제 결제 대신 모의 서버로 확인했습니다.

## 회고

MSA로 쪼개놓고 보니 서비스 간 JWT 검증 로직이 중복되는 게 마음에 좀 걸렸습니다. commonmodule로 공유는 했지만, 다음엔 인증을 Gateway 레벨에서 한 번에 처리하는 구조도 고민해볼 것 같습니다.

토스 결제 연동은 처음 해봤는데 빌링키 발급/자동결제 흐름 자체는 문서가 잘 되어 있어서 생각보다 어렵지 않았습니다. 다만 결제 실패 케이스(카드 한도, 만료 등)를 다양하게 테스트해보진 못한 게 아쉬운 부분입니다. 나중에 모의 서버로 실패 처리는 확인했지만, 실제 카드로 한도 초과나 만료 상황까지 해보진 못했습니다.

## 조원
김영진(백엔드 및 데이터베이스, 팀장), 조병현(프론트엔드), 최지은(기획 및 디자인)
