import * as XLSX from 'xlsx';
import { extractSeries, toNumber } from './series';
import { parseWorkbook } from './readSeriesFile';

// 인베스팅닷컴 "과거 데이터" CSV 형식 (최근 날짜가 맨 위, 빈 거래량 행 포함)
const INVESTING_CSV = [
  '﻿종가,시가,고가,저가,거래량',
  '"351,000","360,500","369,500","343,000",23.40M',
  '"349,000","319,500","354,500","319,500",39.37M',
  '"73,300","73,300","73,300","73,300",',
  '"76,600","76,700","77,100","76,400",11.20M',
].join('\n');

test('올바른 천 단위 쉼표 숫자만 숫자로 읽는다', () => {
  expect(toNumber('351,000')).toBe(351000);
  expect(toNumber(72400)).toBe(72400);
  expect(toNumber('.5')).toBe(0.5);
  expect(toNumber('1,2')).toBeNaN();
  expect(toNumber('23.40M')).toBeNaN();
  expect(toNumber('2026-01-01')).toBeNaN();
  expect(toNumber('')).toBeNaN();
});

test('인베스팅닷컴 CSV는 종가 열을 과거부터 순서대로 읽는다', () => {
  const result = extractSeries(parseWorkbook(INVESTING_CSV, 'string'));
  expect(result).toEqual({ values: [76600, 73300, 349000, 351000], column: '종가', skipped: 0 });
});

test('날짜 열이 있으면 날짜순으로 정렬하고, 열 순서와 관계없이 close를 price보다 먼저 쓴다', () => {
  const csv = 'price,date,close\n1,2026-01-03,30\n1,2026-01-01,10\n1,2026-01-02,20';
  const { values, column } = extractSeries(parseWorkbook(csv, 'string'));
  expect(column).toBe('close');
  expect(values).toEqual([10, 20, 30]);
});

test('날짜를 읽을 수 없으면 뒤집지 않고 파일 순서를 유지한다', () => {
  const csv = '날짜,종가,시가,고가,저가\n어제,"2,000",1,1,1\n오늘,"1,000",1,1,1';
  expect(extractSeries(parseWorkbook(csv, 'string')).values).toEqual([2000, 1000]);
});

test('XLSX 숫자·날짜 셀은 원시값으로 읽어 날짜순 정렬한다', () => {
  const ws = XLSX.utils.aoa_to_sheet([['Date', 'Close'], [new Date(2026, 0, 2), 72400.5], [new Date(2026, 0, 1), 71800]]);
  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, 'S');
  const bytes = XLSX.write(wb, { type: 'array', bookType: 'xlsx' });
  expect(extractSeries(parseWorkbook(bytes, 'array')).values).toEqual([71800, 72400.5]);
});

test('알려진 열 이름이 없으면 날짜가 아닌 첫 번째 숫자 열을 쓰고, 제외한 행 수를 알려준다', () => {
  const csv = 'label,price_krw\na,350000\nb,412000';
  expect(extractSeries(parseWorkbook(csv, 'string'))).toMatchObject({ values: [350000, 412000] });
  const withClose = 'close\n10\n-\n30';
  expect(extractSeries(parseWorkbook(withClose, 'string'))).toMatchObject({ values: [10, 30], skipped: 1 });
});

test('숫자 열이 없으면 빈 결과를 돌려준다', () => {
  expect(extractSeries(parseWorkbook('name\nfoo\nbar', 'string'))).toEqual({ values: [], column: null, skipped: 0 });
});
