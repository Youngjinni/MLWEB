import { useRef, useState } from 'react';
import { readSeriesFile } from '../utils/readSeriesFile';

// 업로드한 CSV/XLSX에서 분석용 숫자 시계열을 읽어 둠
export const useSeriesFile = () => {
  const [file, setFile] = useState({ name: null, values: [] });
  const latest = useRef(0); // 마지막 파일 선택 번호 (늦게 끝난 이전 읽기 결과를 가려냄)

  const handleFile = async (e) => {
    const picked = e.target.files[0];
    if (!picked) return;
    const requestId = ++latest.current;
    setFile({ name: picked.name, values: [] }); // 읽는 동안에는 이전 파일 값으로 실행되지 않게 비움
    try {
      const { values, column, skipped } = await readSeriesFile(picked);
      if (requestId !== latest.current) return; // 그사이 다른 파일을 고르면 이 결과는 버림
      setFile({ name: picked.name, values });
      if (!column || values.length === 0) {
        alert('숫자 데이터를 찾지 못했습니다. 종가(close) 열이 있는지 확인해주세요.');
      } else {
        alert(`'${column}' 열에서 ${values.length}개의 데이터를 불러왔습니다.`
          + (skipped ? ` (숫자가 아닌 ${skipped}개 행은 제외)` : ''));
      }
    } catch {
      if (requestId === latest.current) alert('파일을 읽지 못했습니다.');
    }
  };

  return { values: file.values, fileName: file.name, handleFile };
};

// 분석 1회 실행에 필요한 화면 상태 묶음 (LSTM·RF 공통)
export const useAnalysisRun = () => {
  const [isAnalyzing, setIsAnalyzing] = useState(false);
  const [result, setResult] = useState(null);
  const [progress, setProgress] = useState(0);
  const [lossData, setLossData] = useState([]);
  const [testChart, setTestChart] = useState([]);
  const [metrics, setMetrics] = useState(null);
  const [predictions, setPredictions] = useState([]);

  const start = () => {
    setIsAnalyzing(true); setResult(null); setProgress(0);
    setLossData([]); setTestChart([]); setMetrics(null); setPredictions([]);
  };

  const finish = ({ rows, chart, metrics: m, message }) => {
    setPredictions(rows);
    setTestChart(chart ?? rows.map((r) => ({ index: r.index, 실제값: r.actual, 예측값: r.predicted })));
    setMetrics(m);
    setProgress(100);
    setResult(message);
  };

  // 학습 진행률은 90%까지만 올리고, 예측·채점이 끝난 finish에서 100%로 맞춤
  const onEpoch = (epoch, totalEpochs, loss) => {
    setProgress(Math.round((epoch / totalEpochs) * 90));
    setLossData((prev) => [...prev, { epoch, loss: Number(loss.toPrecision(6)) }]);
  };

  return {
    isAnalyzing, result, progress, lossData, testChart, metrics, predictions,
    setIsAnalyzing, setProgress, setLossData, start, finish, onEpoch,
  };
};
