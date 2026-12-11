import React, { useState } from 'react';
import { Activity, Server } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { API } from '../api/auth';
import { useAnalysisRun, useSeriesFile } from '../hooks/useAnalysis';
import { buildPredictionRows, computeMetrics, findInvalidParam, minMax, prepareWindows } from '../utils/evaluate';
import {
  AnalysisCharts, DataGuide, MetricGrid, ModeToggle, ParamPanel, PredictionTable,
  RunButton, StatusPanel, UploadPanel,
} from '../components/AnalysisParts';

// 파라미터 입력 정의. min/max는 실행 전 범위 검사(findInvalidParam)에도 쓰임
const CONTROLS = [
  { key: 'windowSize',   label: 'Window Size',  type: 'number', min: 5,      max: 90,   step: 5 },
  { key: 'neurons',      label: 'Neurons',       type: 'number', min: 16,     max: 256,  step: 16 },
  { key: 'epochs',       label: 'Epochs',        type: 'number', min: 10,     max: 200,  step: 10 },
  { key: 'batchSize',    label: 'Batch Size',    type: 'number', min: 8,      max: 128,  step: 8 },
  { key: 'learningRate', label: 'Learning Rate', type: 'number', min: 0.0001, max: 0.02, step: 0.0001 },
  { key: 'optimizer',    label: 'Optimizer',     type: 'select', options: ['adam', 'sgd'] },
  { key: 'testRatio',    label: '검증 세트 비율', type: 'number', min: 0.1,    max: 0.4,  step: 0.05 },
];

// LSTM 시계열 분석 화면 (브라우저: tfjs, 서버: mlservice /api/ml/lstm)
const LstmAnalysis = () => {
  const { values: fileData, fileName, handleFile } = useSeriesFile();
  const run = useAnalysisRun();
  const [useServer, setUseServer] = useState(false);
  const navigate = useNavigate();

  const [params, setParams] = useState({
    windowSize: 10, neurons: 64, epochs: 50,
    batchSize: 32, learningRate: 0.001, optimizer: 'adam', testRatio: 0.2,
  });
  const handleParamChange = (key, value) => setParams((p) => ({ ...p, [key]: value }));

  const saveResult = (mse, dirAcc) => API.post('/api/analysis/lstm', {
    ...params, inputDataNm: fileName || 'User_LSTM',
    resultJson: JSON.stringify({ test_mse: mse, direction_accuracy: dirAcc }),
  });

  // ── 서버 분석 ──
  const runServerLstm = async () => {
    run.start();
    try {
      run.setProgress(10);
      const { data: d } = await API.post('/api/ml/lstm', {
        data: fileData, window_size: params.windowSize, neurons: params.neurons,
        epochs: params.epochs, batch_size: params.batchSize,
        learning_rate: params.learningRate, optimizer: params.optimizer,
        test_ratio: params.testRatio,
      });
      run.setLossData(d.train_loss_history.map((loss, i) => ({ epoch: i + 1, loss })));
      run.finish({
        rows: d.test_predictions,
        chart: d.test_chart,
        metrics: {
          mse: d.test_mse, mae: d.test_mae, rmse: d.test_rmse,
          dirAcc: d.direction_accuracy, accuracy: d.accuracy,
          trainSize: d.train_chart.length, testSize: d.test_chart.length,
        },
        message: '서버 LSTM 완료',
      });
      await saveResult(d.test_mse, d.direction_accuracy);
    } catch (err) {
      if (err.response?.status === 403) { alert('구독자만 이용 가능한 기능입니다.'); navigate('/payment'); }
      else alert('서버 분석 중 오류가 발생했습니다.');
    } finally { run.setIsAnalyzing(false); }
  };

  // ── 브라우저 분석 (TensorFlow.js) ──
  const runBrowserLstm = async () => {
    const winSize = parseInt(params.windowSize);
    if (fileData.length < winSize + 10) return alert('데이터가 부족합니다.');
    run.start();
    const tf = window.tf; // tfjs는 public/index.html에서 CDN 스크립트로 불러옴
    // tfjs 텐서는 GC가 치우지 않고, compile에 넘긴 optimizer는 model.dispose()로 안 지워져 모아 두었다가 finally에서 해제
    const disposables = [];
    const track = (resource) => { disposables.push(resource); return resource; };
    try {
      const { split, xTrain, yTrain, xTest, yTest, unscale } = prepareWindows(fileData, winSize, params.testRatio);
      const toSeq = (windows) => windows.map((w) => w.map((v) => [v]));
      const xTr = track(tf.tensor3d(toSeq(xTrain)));
      const yTr = track(tf.tensor2d(yTrain, [yTrain.length, 1]));
      const xTe = track(tf.tensor3d(toSeq(xTest)));

      const model = track(tf.sequential());
      model.add(tf.layers.lstm({ units: parseInt(params.neurons), inputShape: [winSize, 1] }));
      model.add(tf.layers.dense({ units: 1 }));
      const lr = parseFloat(params.learningRate);
      const optimizer = track(params.optimizer === 'sgd' ? tf.train.sgd(lr) : tf.train.adam(lr));
      model.compile({ optimizer, loss: 'meanSquaredError' });

      const epochs = parseInt(params.epochs);
      await model.fit(xTr, yTr, {
        epochs, batchSize: parseInt(params.batchSize), verbose: 0,
        callbacks: { onEpochEnd: (epoch, logs) => run.onEpoch(epoch + 1, epochs, logs.loss) },
      });

      const preds = Array.from(track(model.predict(xTe)).dataSync(), unscale);
      const { min, max } = minMax(fileData); // 추정 정확도 분모는 서버(mlservice)와 같이 전체 구간 범위
      const { metrics, raw } = computeMetrics(yTest, preds, max - min, split);
      run.finish({ rows: buildPredictionRows(yTest, preds, split), metrics, message: '브라우저 LSTM 완료' });
      await saveResult(raw.mse, raw.dirAcc);
    } catch (err) {
      alert('에러: ' + err.message);
    } finally {
      disposables.forEach((r) => { try { r.dispose(); } catch { /* 이미 해제된 리소스 */ } });
      run.setIsAnalyzing(false);
    }
  };

  const runLstm = () => {
    const invalid = findInvalidParam(CONTROLS, params);
    if (invalid) return alert(`'${invalid}' 값을 입력 범위 안으로 맞춰주세요.`);
    return useServer ? runServerLstm() : runBrowserLstm();
  };
  const canRun = !run.isAnalyzing && fileData.length > 0;

  return (
    <div className="page">
      <div className="shell analysis-layout">

        <div className="analysis-header">
          <div>
            <p className="eyebrow"><Activity size={14} /> Window 기반 딥러닝 예측</p>
            <h1>LSTM 시계열 분석</h1>
          </div>
          <div className="analysis-actions">
            <ModeToggle useServer={useServer} onChange={setUseServer} />
            <RunButton running={run.isAnalyzing} disabled={!canRun} onClick={runLstm}>
              {run.isAnalyzing ? '분석 중' : '분석 실행'}
            </RunButton>
          </div>
        </div>

        {useServer && <div className="mode-notice"><Server size={16} /> 서버 자원으로 학습합니다.</div>}

        <div className="analysis-grid">
          <UploadPanel fileName={fileName} onFile={handleFile} />
          <ParamPanel controls={CONTROLS} params={params} onChange={handleParamChange} />
          <StatusPanel isAnalyzing={run.isAnalyzing} result={run.result} progress={run.progress} rows={[
            ['모드', useServer ? '서버' : '브라우저'],
            ['학습 / 검증', `${Math.round((1 - params.testRatio) * 100)}% / ${Math.round(params.testRatio * 100)}%`],
            ['Epochs', params.epochs],
          ]} />
        </div>

        <RunButton className="run-button" running={run.isAnalyzing} disabled={!canRun} onClick={runLstm}>
          {run.isAnalyzing ? `학습 중... (${run.progress}%)` : useServer ? '서버 LSTM 분석' : 'LSTM 분석 실행'}
        </RunButton>

        {run.metrics && (
          <>
            <MetricGrid metrics={run.metrics} />
            <AnalysisCharts lossData={run.lossData} testChart={run.testChart} color="#3182f6"
              lossSubtitle="학습 세트 오차 곡선"
              lossBadge={<span className="status-badge blue"><Activity size={13} /> Train</span>} />
            <PredictionTable predictions={run.predictions} icon={<Activity size={20} />} />
            <div className="result-banner success">{run.result} — 방향 정확도 {run.metrics.dirAcc}% / RMSE {run.metrics.rmse}</div>
          </>
        )}

        <DataGuide
          title="LSTM에 적합한 데이터 가이드"
          iconColor="var(--blue)"
          suitable={<>
            <li><strong>주가 / 코인 가격</strong> — 종가, 시가, 거래량</li>
            <li><strong>기상 데이터</strong> — 일별 기온, 강수량</li>
            <li><strong>수요 예측</strong> — 전력 소비량, 판매량</li>
            <li><strong>센서 데이터</strong> — 진동, 압력 등 연속 측정값</li>
          </>}
          tips={<>
            <li><strong>방향 정확도 55% 이상</strong>이면 의미 있는 수준</li>
            <li>RMSE는 낮을수록 예측이 정확</li>
            <li>검증 세트는 학습에 사용되지 않은 데이터</li>
            <li>학습 Loss가 수렴하지 않으면 epochs 늘리기</li>
          </>}
        />

      </div>
    </div>
  );
};

export default LstmAnalysis;
