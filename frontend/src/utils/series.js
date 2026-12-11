// 업로드한 표(행 객체 배열)에서 분석에 쓸 숫자 열 하나를 골라 시간 순서(과거 → 최근)로 돌려줌. 순서를 판단할 수 없으면 파일 순서 그대로
// 기준 형식: 인베스팅닷컴 "과거 데이터" CSV (종가,시가,고가,저가,거래량 / 최근 날짜가 맨 위)

const VALUE_COLUMNS = ['종가', 'close', 'adj close', 'price']; // 앞에 있을수록 우선
const DATE_COLUMNS = ['날짜', 'date'];
const INVESTING_COLUMNS = ['종가', '시가', '고가', '저가'];

// 열 이름 비교용 (CSV 첫 헤더에 붙는 BOM 제거, 대소문자 무시)
const normalize = (key) => String(key).replace(/^﻿/, '').trim().toLowerCase();

// 숫자 셀은 그대로, 문자열은 "351,000"처럼 올바른 천 단위 쉼표만 허용. "23.40M"·날짜·"1,2"는 NaN
export const toNumber = (value) => {
  if (typeof value === 'number') return Number.isFinite(value) ? value : NaN;
  const text = String(value ?? '').trim();
  if (!/^-?(\d{1,3}(,\d{3})+|\d*)(\.\d+)?$/.test(text) || !/\d/.test(text)) return NaN;
  return Number(text.replace(/,/g, ''));
};

// 날짜는 XLSX 일련번호(숫자) 또는 Date.parse가 읽는 문자열(YYYY-MM-DD 권장)
const toTime = (value) => (typeof value === 'number' ? value : Date.parse(value));

const isNumericColumn = (rows, key) =>
  rows.filter((row) => !Number.isNaN(toNumber(row[key]))).length >= rows.length * 0.9;

// 행을 과거 → 최근 순으로 정렬 (날짜 열 우선, 없으면 형식으로 판단. 둘 다 안 되면 원래 순서)
const orderByTime = (rows, keys, dateKey) => {
  if (dateKey) {
    const times = rows.map((row) => toTime(row[dateKey]));
    if (times.every((t) => !Number.isNaN(t))) {
      return rows.map((row, i) => [times[i], row]).sort((a, b) => a[0] - b[0]).map(([, row]) => row);
    }
    return rows; // 날짜를 못 읽으면 파일 순서 그대로
  }
  // 날짜 열이 없는 인베스팅닷컴 형식은 최근 날짜가 위에 있으므로 뒤집어서 과거부터 씀
  const names = keys.map(normalize);
  if (INVESTING_COLUMNS.every((c) => names.includes(c))) return [...rows].reverse();
  return rows;
};

export const extractSeries = (rows) => {
  const empty = { values: [], column: null, skipped: 0 };
  if (!rows.length) return empty;
  const keys = Object.keys(rows[0]);
  const keyOf = (name) => keys.find((k) => normalize(k) === name);
  const dateKey = DATE_COLUMNS.map(keyOf).find(Boolean);

  const valueKey = VALUE_COLUMNS.map(keyOf).find(Boolean)
    ?? keys.find((k) => k !== dateKey && isNumericColumn(rows, k));
  if (!valueKey) return empty;

  const numbers = orderByTime(rows, keys, dateKey).map((row) => toNumber(row[valueKey]));
  const values = numbers.filter((v) => !Number.isNaN(v));
  return { values, column: normalize(valueKey), skipped: numbers.length - values.length };
};
