# ERD

테이블 사이에 DB 외래키(FK)는 걸지 않았습니다. 아래 선은 `USER_ID`·`POST_ID`·`CMET_ID` 값으로 이어지는 **논리적 관계**이고, 참조가 맞는지는 일부 경로에서만 애플리케이션이 확인합니다(예: 댓글 저장 때 게시글 존재는 확인하지 않음). 이유는 [README의 "FK를 안 건 이유"](../../README.md#설계하면서-고민했던-부분들)에 적었습니다.

컬럼 정의 전체는 [schema.sql](schema.sql)에 있습니다(데모 DB에서 조회한 실제 스키마).

```mermaid
erDiagram
    ML_USER ||..o{ ML_USER_TOKEN : "리프레시 토큰(미사용)"
    ML_USER ||..o{ ML_PAY_HIS : "결제"
    ML_USER ||..o{ ML_MODEL_LSTM : "LSTM 분석"
    ML_USER ||..o{ ML_MODEL_RF : "RF 분석"
    ML_USER ||..o{ ML_COMM_POST : "작성"
    ML_USER ||..o{ ML_COMM_CMET : "작성"
    ML_USER ||..o{ ML_COMM_POST_LIKE : "좋아요"
    ML_USER ||..o{ ML_COMM_CMET_LIKE : "좋아요"
    ML_COMM_POST ||..o{ ML_COMM_CMET : "댓글"
    ML_COMM_POST ||..o{ ML_COMM_POST_LIKE : "좋아요"
    ML_COMM_CMET ||..o{ ML_COMM_CMET_LIKE : "좋아요"

    ML_USER {
        NUMBER USER_ID PK
        VARCHAR2 ID UK "로그인 아이디"
        VARCHAR2 EMAIL UK
        VARCHAR2 NM "닉네임"
        VARCHAR2 PW "BCrypt 해시"
        NUMBER SUBSC_YN "구독 여부 1/0"
        TIMESTAMP SUBSC_DT
        TIMESTAMP CRTR_DT
    }
    ML_USER_TOKEN {
        NUMBER TOKEN_ID PK
        NUMBER USER_ID
        VARCHAR2 REFRESH_TOKEN
        TIMESTAMP EXPIRY_DT
        VARCHAR2 DEVICE_INFO
        TIMESTAMP CRTR_DT
    }
    ML_PAY_HIS {
        NUMBER PAY_ID PK
        NUMBER USER_ID
        VARCHAR2 PAYMENT_KEY "결제 키 또는 빌링키"
        VARCHAR2 ORDER_NAME
        NUMBER AMOUNT
        VARCHAR2 METHOD
        VARCHAR2 STATUS "BILLING_KEY, DONE, FAILED, CANCELLED"
        TIMESTAMP PAID_DT
        TIMESTAMP EXPIRE_DT "구독 만료 예정일"
        TIMESTAMP CRTR_DT
    }
    ML_MODEL_LSTM {
        NUMBER ANAL_ID PK
        NUMBER USER_ID
        VARCHAR2 INPUT_DATA_NM
        NUMBER WINDOW_SIZE
        NUMBER HIDDEN_LAYERS
        NUMBER NEURONS
        NUMBER EPOCHS
        NUMBER BATCH_SIZE
        FLOAT LEARNING_RATE
        VARCHAR2 OPTIMIZER
        FLOAT LOSS_VAL
        CLOB RESULT_JSON
        VARCHAR2 GRAPH_URL
        TIMESTAMP CRTR_DT
    }
    ML_MODEL_RF {
        NUMBER ANAL_ID PK
        NUMBER USER_ID
        VARCHAR2 INPUT_DATA_NM
        NUMBER N_ESTIMATORS
        NUMBER MAX_DEPTH
        NUMBER MIN_SAMPLES_SPLIT
        VARCHAR2 CRITERION
        FLOAT ACCURACY
        CLOB RESULT_JSON
        VARCHAR2 GRAPH_URL
        TIMESTAMP CRTR_DT
    }
    ML_COMM_POST {
        NUMBER POST_ID PK
        NUMBER USER_ID
        VARCHAR2 POST_NM
        VARCHAR2 CONT
        CLOB IMG_URL
        NUMBER LIKE_CNT
        NUMBER VIEW_CNT
        TIMESTAMP CRTR_DT
    }
    ML_COMM_POST_LIKE {
        NUMBER POST_ID PK
        NUMBER USER_ID PK
        NUMBER LIKE_YN "1 좋아요, 0 취소"
    }
    ML_COMM_CMET {
        NUMBER CMET_ID PK
        NUMBER POST_ID
        NUMBER USER_ID
        VARCHAR2 CONT
        NUMBER LIKE_CNT
        TIMESTAMP CRTR_DT
    }
    ML_COMM_CMET_LIKE {
        NUMBER CMET_ID PK
        NUMBER USER_ID PK
        NUMBER LIKE_YN
    }
```

## 설계 메모

| 항목 | 내용 |
|---|---|
| 좋아요 중복 방지 | `(POST_ID, USER_ID)` 복합 PK라 게시글·사용자 조합당 한 행만 생깁니다. 누르면 `LIKE_YN`을 1/0으로 바꿉니다. |
| 좋아요 수 동시성 | 게시글 좋아요 토글(`togglePostLike`)은 게시글 행을 `SELECT ... FOR UPDATE`(JPA `PESSIMISTIC_WRITE`)로 잠가 같은 글의 요청을 하나씩 처리하고, `LIKE_YN = 1`인 행을 다시 세어 `LIKE_CNT`에 저장합니다. |
| 구독 확인 | 서버 분석 요청마다 `ML_USER.SUBSC_YN`을 조회합니다. 결제 직후 토큰에 남은 옛 구독 정보로 판단하지 않기 위해서입니다. |
| PK 생성 | 단일 PK는 시퀀스 없이 `System.currentTimeMillis()` 기반으로 만듭니다(좋아요 테이블은 기존 ID를 묶은 복합 PK). 같은 밀리초에 요청이 겹치면 중복될 수 있어 SEQUENCE로 바꾸는 것이 다음 작업입니다. |
| 인덱스 | PK·UK 외에 보조 인덱스가 없습니다(`USER_IND_COLUMNS`로 확인). 데이터가 늘면 `USER_ID`(내 분석 목록·결제 이력)와 `ML_COMM_CMET.POST_ID`(게시글의 댓글) 인덱스가 먼저 필요합니다. |
