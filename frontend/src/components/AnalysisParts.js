import React, { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { BookOpen, FileSpreadsheet, Play, RefreshCw, Server, Settings, UploadCloud, Zap } from 'lucide-react';
import { LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, Legend, ResponsiveContainer } from 'recharts';
import { isSubscribedUser } from '../utils/token';

// LSTM·RF 분석 화면이 같이 쓰는 화면 조각들

// 업로드 패널의 형식 예시용 고정 샘플 (실제 업로드 데이터와 무관)
const SAMPLE_ROWS = [
  { close: '76,600', open: '76,700', high: '77,100', volume: '11.20M' },
  { close: '76,500', open: '77,000', high: '77,500', volume: '11.02M' },
  { close: '74,700', open: '77,400', high: '77,700', volume: '25.83M' },
];
const PAGE_SIZE = 20;
const AXIS_TICK = { fill: '#8b95a1', fontSize: 12 };

// 브라우저/서버 실행 모드 전환. 서버 모드는 구독자만 (아니면 결제 화면으로 이동)
export const ModeToggle = ({ useServer, onChange }) => {
  const navigate = useNavigate();
  const subscribed = isSubscribedUser();
  const selectServer = () => {
    if (!subscribed) { alert('구독자 전용 기능입니다.'); navigate('/payment'); return; }
    onChange(true);
  };
  return (
    <div className="segmented">
      <button className={!useServer ? 'is-active' : ''} type="button" onClick={() => onChange(false)}>브라우저</button>
      <button className={useServer ? 'is-active' : ''} type="button" onClick={selectServer}>
        <Server size={13} className="icon-gap" />서버{!subscribed && ' 🔒'}
      </button>
    </div>
  );
};

// 실행 버튼 (실행 중이면 회전 아이콘). 하단 큰 버튼(run-button)은 아이콘도 크게
export const RunButton = ({ className = 'primary-button compact', running, disabled, onClick, children }) => {
  const size = className.startsWith('run-button') ? 18 : 16;
  return (
    <button className={className} type="button" onClick={onClick} disabled={disabled}>
      {running ? <RefreshCw className="spin" size={size} /> : <Play size={size} />}
      {children}
    </button>
  );
};

// CSV/XLSX 파일 선택 패널 (실제 input은 숨기고 버튼으로 엶)
export const UploadPanel = ({ fileName, onFile }) => {
  const inputRef = useRef(null);
  return (
    <section className="tool-panel">
      <div className="panel-title"><UploadCloud size={20} /><h2>CSV 데이터</h2></div>
      <input ref={inputRef} className="visually-hidden" type="file" accept=".csv,.xlsx" onChange={onFile} />
      <button className="file-drop" type="button" onClick={() => inputRef.current?.click()}>
        <FileSpreadsheet size={28} />
        <span>{fileName || '파일을 선택하세요'}</span>
        <strong>CSV / XLSX 선택</strong>
      </button>
      <div className="data-table">
        <div className="table-row table-head"><span>종가</span><span>시가</span><span>고가</span><span>거래량</span></div>
        {SAMPLE_ROWS.map((row) => (
          <div className="table-row" key={row.close + row.volume}>
            <span>{row.close}</span><span>{row.open}</span><span>{row.high}</span><span>{row.volume}</span>
          </div>
        ))}
      </div>
    </section>
  );
};

// controls 정의대로 숫자 입력·선택 상자를 그리는 파라미터 패널
export const ParamPanel = ({ controls, params, onChange }) => (
  <section className="tool-panel">
    <div className="panel-title"><Settings size={20} /><h2>파라미터</h2></div>
    <div className="control-grid">
      {controls.map((ctrl) => (
        <label key={ctrl.key} className="param-control">
          <span>{ctrl.label}</span>
          {ctrl.type === 'select' ? (
            <select value={params[ctrl.key]} onChange={(e) => onChange(ctrl.key, e.target.value)}>
              {ctrl.options.map((o) => <option key={o} value={o}>{o}</option>)}
            </select>
          ) : (
            <input type="number" min={ctrl.min} max={ctrl.max} step={ctrl.step}
              value={params[ctrl.key]} onChange={(e) => onChange(ctrl.key, parseFloat(e.target.value))} />
          )}
        </label>
      ))}
    </div>
  </section>
);

// 진행률과 요약 항목(rows: [라벨, 값] 배열)을 보여 주는 상태 패널
export const StatusPanel = ({ isAnalyzing, result, progress, rows }) => (
  <section className="tool-panel">
    <div className="panel-title"><Zap size={20} /><h2>실행 상태</h2></div>
    <div className="progress-head">
      <span>{isAnalyzing ? '실행 중' : result ? '완료' : '대기'}</span>
      <strong>{progress}%</strong>
    </div>
    <div className="progress-track"><span style={{ width: `${progress}%` }} /></div>
    <div className="result-list">
      {rows.map(([label, value]) => <div key={label}><span>{label}</span><strong>{value}</strong></div>)}
    </div>
  </section>
);

// 방향 정확도 색상: 55% 이상 양호(데이터 가이드의 "의미 있는 수준"), 45% 미만 미흡
const dirTone = (dirAcc) => (dirAcc >= 55 ? 'is-good' : dirAcc >= 45 ? 'is-mid' : 'is-bad');

const MetricCard = ({ label, value, sub, tone = '' }) => (
  <div className="metric-card">
    <div className="metric-label">{label}</div>
    <div className={`metric-value ${tone}`}>{value}</div>
    {sub && <div className="metric-sub">{sub}</div>}
  </div>
);

// 검증 세트 지표 카드 묶음
export const MetricGrid = ({ metrics }) => (
  <div className="metric-grid">
    <MetricCard label="방향 정확도" value={`${metrics.dirAcc}%`} sub="상승/하락 방향 일치율" tone={dirTone(metrics.dirAcc)} />
    <MetricCard label="추정 정확도" value={`${metrics.accuracy}%`} sub="1 - RMSE/Range" />
    <MetricCard label="RMSE" value={metrics.rmse} sub="루트 평균제곱오차" />
    <MetricCard label="MAE" value={metrics.mae} sub="평균절대오차" />
    <MetricCard label="학습 / 검증" value={`${metrics.trainSize} / ${metrics.testSize}`} sub="샘플 수" tone="is-muted" />
  </div>
);

// 학습 Loss 곡선과 검증 세트 실제값/예측값 차트
export const AnalysisCharts = ({ lossData, testChart, color, lossSubtitle, lossBadge }) => (
  <div className="chart-grid">
    <section className="tool-panel">
      <div className="chart-header">
        <div><h2>Training Loss</h2><span>{lossSubtitle}</span></div>
        {lossBadge}
      </div>
      <div className="chart-box">
        <ResponsiveContainer width="100%" height="100%">
          <LineChart data={lossData} margin={{ top: 8, right: 18, bottom: 8, left: 0 }}>
            <CartesianGrid stroke="#eef1f4" vertical={false} />
            <XAxis dataKey="epoch" axisLine={false} tickLine={false} tick={AXIS_TICK} />
            <YAxis axisLine={false} tickLine={false} tick={AXIS_TICK} width={38} />
            <Tooltip />
            <Line type="monotone" dataKey="loss" stroke={color} strokeWidth={2.5} dot={false} />
          </LineChart>
        </ResponsiveContainer>
      </div>
    </section>

    <section className="tool-panel">
      <div className="chart-header">
        <div><h2>검증 세트 예측</h2><span>모델이 본 적 없는 데이터</span></div>
        <span className="status-badge success">Test</span>
      </div>
      <div className="chart-box">
        <ResponsiveContainer width="100%" height="100%">
          <LineChart data={testChart} margin={{ top: 8, right: 18, bottom: 8, left: 0 }}>
            <CartesianGrid stroke="#eef1f4" vertical={false} />
            <XAxis dataKey="index" axisLine={false} tickLine={false} tick={AXIS_TICK} />
            <YAxis axisLine={false} tickLine={false} tick={AXIS_TICK} width={50} />
            <Tooltip />
            <Legend iconType="circle" />
            <Line type="monotone" dataKey="실제값" stroke="#191f28" strokeWidth={2.5} dot={false} />
            <Line type="monotone" dataKey="예측값" stroke={color} strokeWidth={2.5} dot={false} strokeDasharray="5 5" />
          </LineChart>
        </ResponsiveContainer>
      </div>
    </section>
  </div>
);

// 검증 세트 행별 예측값 표 (PAGE_SIZE개씩 페이지 이동)
export const PredictionTable = ({ predictions, icon }) => {
  const [page, setPage] = useState(0);
  useEffect(() => setPage(0), [predictions]); // 새로 분석하면 첫 페이지로

  const totalPages = Math.ceil(predictions.length / PAGE_SIZE);
  const rows = predictions.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);

  return (
    <section className="tool-panel">
      <div className="panel-title spread">
        <div className="panel-title-group">
          {icon}
          <h2>검증 세트 상세 예측값</h2>
          <span className="panel-count">총 {predictions.length}개</span>
        </div>
        <div className="pager">
          <button className="secondary-button compact" onClick={() => setPage((p) => Math.max(0, p - 1))} disabled={page === 0}>이전</button>
          <span>{page + 1} / {totalPages}</span>
          <button className="secondary-button compact" onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))} disabled={page >= totalPages - 1}>다음</button>
        </div>
      </div>

      <div className="table-scroll">
        <table className="prediction-table">
          <thead>
            <tr>{['인덱스', '실제값', '예측값', '오차', '오차율', '방향'].map((h) => <th key={h}>{h}</th>)}</tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.index}>
                <td className="col-index">#{row.index}</td>
                <td className="col-actual">{row.actual.toLocaleString()}</td>
                <td className="col-pred">{row.predicted.toLocaleString()}</td>
                <td className={row.diff > 0 ? 'is-up' : 'is-down'}>{row.diff > 0 ? '+' : ''}{row.diff.toLocaleString()}</td>
                <td className="col-pct">{row.diff_pct}%</td>
                <td>
                  {/* 첫 행은 비교할 직전 값이 없어 방향을 표시하지 않음 */}
                  {row.index === predictions[0]?.index
                    ? <span className="dir-none">—</span>
                    : <span className={row.direction_ok ? 'dir-ok' : 'dir-miss'}>{row.direction_ok ? '✓ 일치' : '✗ 불일치'}</span>}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
};

// 모델별 적합한 데이터·결과 해석 안내 박스
export const DataGuide = ({ title, iconColor, suitable, tips }) => (
  <div className="data-guide">
    <p className="data-guide-title"><BookOpen size={18} color={iconColor} /> {title}</p>
    <div className="guide-blocks">
      <div className="guide-block">
        <h4>✅ 적합한 데이터</h4>
        <ul>{suitable}</ul>
      </div>
      <div className="guide-block">
        <h4>📊 결과 해석</h4>
        <ul>{tips}</ul>
      </div>
    </div>
    <div className="data-format-box">
      <span className="comment"># 예시 CSV (종가·close 열을 찾아 사용, 최근 날짜가 위에 있는 인베스팅닷컴 형식도 지원)</span>{'\n'}
      종가,시가,고가,저가,거래량{'\n'}
      <span className="value">"76,600","76,700","77,100","76,400",11.20M{'\n'}"76,500","77,000","77,500","76,400",11.02M</span>
    </div>
  </div>
);
