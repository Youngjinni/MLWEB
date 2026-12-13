import React, { useState } from 'react';
import { BarChart3, Server } from 'lucide-react';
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
  { key: 'windowSize',      label: '윈도우 크기',       type: 'number', min: 5,     max: 100, step: 5 },
  { key: 'nEstimators',     label: 'N Estimators',      type: 'number', min: 20,    max: 300, step: 10 },
  { key: 'maxDepth',        label: 'Max Depth',         type: 'number', min: 2,     max: 30,  step: 1 },
  { key: 'minSamplesSplit', label: 'Min Samples Split', type: 'number', min: 2,     max: 20,  step: 1 },
  { key: 'criterion',       label: '지표',               type: 'select', options: ['squared_error', 'absolute_error'] },
  { key: 'learningRate',    label: '학습률 (브라우저)',  type: 'number', min: 0.001, max: 0.2, step: 0.001 },
  { key: 'epochs',          label: 'Epochs (브라우저)', type: 'number', min: 10,    max: 200, step: 10 },
  { key: 'testRatio',       label: '검증 세트 비율',    type: 'number', min: 0.1,   max: 0.4, step: 0.05 },
];

// Random Forest 분석 화면 (브라우저: Dense 신경망 근사, 서버: mlservice /api/ml/rf)
const RfAnalysis = () => {
  const { values: fileData, fileName, handleFile } = useSeriesFile();
  const run = useAnalysisRun();
  const [useServer, setUseServer] = useState(false);
  const navigate = useNavigate();

  const [params, setParams] = useState({
    windowSize: 10, nEstimators: 100, maxDepth: 10,
    minSamplesSplit: 2, criterion: 'squared_error',
    learningRate: 0.01, epochs: 30, testRatio: 0.2,
  });
  const handleParamChange = (key, value) => setParams((p) => ({ ...p, [key]: value }));

  const saveResult = (accuracy, mse) => API.post('/api/analysis/rf', {
    ...params, inputDataNm: fileName || 'User_RF',
    accuracy, resultJson: JSON.stringify({ test_mse: mse }),
  });

  // ── 서버 분석 (scikit-learn RandomForestRegressor) ──
  const runServerRf = async () => {
    run.start();
    try {
      run.setProgress(10);
      const { data: d } = await API.post('/api/ml/rf', {
        data: fileData, window_size: params.windowSize, n_estimators: params.nEstimators,
        max_depth: params.maxDepth, min_samples_split: params.minSamplesSplit,
        criterion: params.criterion, test_ratio: params.testRatio,
      });
      run.setLossData([{ epoch: 1, loss: d.train_final_loss }]);
      run.finish({
        rows: d.test_predictions,
        chart: d.test_chart,
        metrics: {
          mse: d.test_mse, mae: d.test_mae, rmse: d.test_rmse,
          dirAcc: d.direction_accuracy, accuracy: d.accuracy,
          trainSize: d.train_chart.length, testSize: d.test_chart.length,
        },
        message: '서버 RF 분석 완료',
      });
      await saveResult(d.accuracy, d.test_mse);
    } catch (err) {
      if (err.response?.status === 403) { alert('구독자만 이용 가능한 기능입니다.'); navigate('/payment'); }
      else alert('서버 분석 중 오류가 발생했습니다.');
    } finally { run.setIsAnalyzing(false); }
  };

  // ── 브라우저 분석: TensorFlow.js에는 RF가 없어 Dense 신경망으로 근사 ──
  const runBrowserRf = async () => {
    const winSize = parseInt(params.windowSize);
    if (fileData.length < winSize + 10) return alert('데이터가 부족합니다.');
    run.start();
    const tf = window.tf; // tfjs는 public/index.html에서 CDN 스크립트로 불러옴
    // tfjs 텐서는 GC가 치우지 않고, compile에 넘긴 optimizer는 model.dispose()로 안 지워져 모아 두었다가 finally에서 해제
    const disposables = [];
    const track = (resource) => { disposables.push(resource); return resource; };
    try {
      const { split, xTrain, yTrain, xTest, yTest, unscale } = prepareWindows(fileData, winSize, params.testRatio);
      const xTr = track(tf.tensor2d(xTrain));
      const yTr = track(tf.tensor2d(yTrain, [yTrain.length, 1]));
      const xTe = track(tf.tensor2d(xTest));

      const model = track(tf.sequential());
      model.add(tf.layers.dense({
        units: parseInt(params.nEstimators),
        activation: params.criterion === 'squared_error' ? 'relu' : 'tanh',
        inputShape: [winSize],
      }));
      model.add(tf.layers.dense({ units: 1 }));
      model.compile({ optimizer: track(tf.train.adam(params.learningRate)), loss: 'meanSquaredError' });

      const epochs = parseInt(params.epochs);
      await model.fit(xTr, yTr, {
        epochs, batchSize: 32,
        callbacks: { onEpochEnd: (epoch, logs) => run.onEpoch(epoch + 1, epochs, logs.loss) },
      });

      const preds = Array.from(track(model.predict(xTe)).dataSync(), unscale);
      const { min, max } = minMax(fileData); // 추정 정확도 분모는 서버(mlservice)와 같이 전체 구간 범위
      const { metrics, raw } = computeMetrics(yTest, preds, max - min, split);
      run.finish({ rows: buildPredictionRows(yTest, preds, split), metrics, message: '브라우저 RF 분석 완료' });
      await saveResult(raw.accuracy, raw.mse); // 저장은 반올림 전 값
    } catch (err) {
      alert('에러: ' + err.message);
    } finally {
      disposables.forEach((r) => { try { r.dispose(); } catch { /* 이미 해제된 리소스 */ } });
      run.setIsAnalyzing(false);
    }
  };

  const runRf = () => {
    const invalid = findInvalidParam(CONTROLS, params);
    if (invalid) return alert(`'${invalid}' 값을 입력 범위 안으로 맞춰주세요.`);
    return useServer ? runServerRf() : runBrowserRf();
  };
  const canRun = !run.isAnalyzing && fileData.length > 0;

  return (
    <div className="page">
      <div className="shell analysis-layout is-rf">

        <div className="analysis-header">
          <div>
            <p className="eyebrow"><BarChart3 size={14} /> 트리 앙상블 기반 예측</p>
            <h1>Random Forest 분석</h1>
          </div>
          <div className="analysis-actions">
            <ModeToggle useServer={useServer} onChange={setUseServer} />
            <RunButton running={run.isAnalyzing} disabled={!canRun} onClick={runRf}>
              {run.isAnalyzing ? '분석 중' : '분석 실행'}
            </RunButton>
          </div>
        </div>

        {useServer && (
          <div className="mode-notice"><Server size={16} /> 서버 자원으로 학습합니다. scikit-learn RandomForestRegressor 사용.</div>
        )}

        <div className="analysis-grid">
          <UploadPanel fileName={fileName} onFile={handleFile} />
          <ParamPanel controls={CONTROLS} params={params} onChange={handleParamChange} />
          <StatusPanel isAnalyzing={run.isAnalyzing} result={run.result} progress={run.progress} rows={[
            ['모드', useServer ? '서버' : '브라우저'],
            ['학습 / 검증', `${Math.round((1 - params.testRatio) * 100)}% / ${Math.round(params.testRatio * 100)}%`],
            ['Trees', `${params.nEstimators}개`],
          ]} />
        </div>

        <RunButton className="run-button rf" running={run.isAnalyzing} disabled={!canRun} onClick={runRf}>
          {run.isAnalyzing ? `분석 중... (${run.progress}%)` : useServer ? '서버 RF 분석' : 'RF 분석 실행'}
        </RunButton>

        {run.metrics && (
          <>
            <MetricGrid metrics={run.metrics} />
            <AnalysisCharts lossData={run.lossData} testChart={run.testChart} color="#00a66a" lossSubtitle="학습 오차" />
            <PredictionTable predictions={run.predictions} icon={<BarChart3 size={20} />} />
            <div className="result-banner rf">{run.result} — 방향 정확도 {run.metrics.dirAcc}% / RMSE {run.metrics.rmse}</div>
          </>
        )}

        <DataGuide
          title="Random Forest에 적합한 데이터 가이드"
          iconColor="var(--green)"
          suitable={<>
            <li><strong>부동산 가격</strong> — 면적, 층수, 지역 등 다변수</li>
            <li><strong>매출 예측</strong> — 마케팅비, 계절성 포함</li>
            <li><strong>품질 분류</strong> — 제조 공정 측정값</li>
            <li><strong>이상 감지</strong> — 정상 vs 비정상 패턴</li>
          </>}
          tips={<>
            <li><strong>방향 정확도 55% 이상</strong>이면 의미 있는 수준</li>
            <li>서버 모드는 진짜 RF, 브라우저는 <strong>Dense 신경망으로 근사</strong></li>
            <li>RMSE가 가격 범위의 <strong>5% 이내</strong>면 우수한 예측</li>
            <li>과적합 확인: 학습 loss가 낮고 검증 RMSE가 높으면 과적합</li>
          </>}
        />

      </div>
    </div>
  );
};

export default RfAnalysis;
