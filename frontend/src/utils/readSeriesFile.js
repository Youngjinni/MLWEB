import * as XLSX from 'xlsx';
import { extractSeries } from './series';

// FileReader를 Promise로 감쌈
const readFile = (file, method) => new Promise((resolve, reject) => {
  const reader = new FileReader();
  reader.onload = () => resolve(reader.result);
  reader.onerror = () => reject(reader.error);
  reader[method](file);
});

// CSV 문자열/XLSX 바이트를 행 객체 배열로 변환. CSV는 값을 문자열 그대로(raw) 두고, XLSX는 숫자·날짜 셀을 원시값으로 받아 series.js에서 변환
export const parseWorkbook = (data, type) => {
  const wb = XLSX.read(data, type === 'string' ? { type, raw: true } : { type });
  return XLSX.utils.sheet_to_json(wb.Sheets[wb.SheetNames[0]], { defval: '' });
};

// 파일을 읽어 분석용 시계열 추출. CSV는 UTF-8 텍스트로 읽어야 한글 헤더(종가 등)가 깨지지 않음
export const readSeriesFile = async (file) => {
  const isCsv = file.name.toLowerCase().endsWith('.csv');
  const rows = isCsv
    ? parseWorkbook(await readFile(file, 'readAsText'), 'string')
    : parseWorkbook(await readFile(file, 'readAsArrayBuffer'), 'array');
  return extractSeries(rows);
};
