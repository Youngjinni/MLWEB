import { buildPredictionRows, computeMetrics, findInvalidParam, minMax, prepareWindows } from './evaluate';

test('정규화는 학습 구간 값으로만 하고, 검증 정답은 원래 값으로 남긴다', () => {
  const series = [10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 110, 120];
  const { split, xTrain, yTrain, yTest, unscale } = prepareWindows(series, 2, 0.2);

  expect(split).toBe(8);                    // 윈도우 10개 중 8개가 학습
  expect(xTrain[0][0]).toBe(0);             // 학습 구간(10~100) 기준 min-max
  expect(xTrain[0][1]).toBeCloseTo(1 / 9);
  expect(yTrain[7]).toBe(1);                // 학습 구간 마지막 값 100 → 1
  expect(yTest).toEqual([110, 120]);
  expect(unscale(1)).toBe(100);
});

test('검증 표본이 2개 미만이거나 윈도우가 0이면 오류를 낸다', () => {
  const series = [1, 2, 3, 4, 5, 6];
  expect(() => prepareWindows(series, 0, 0.2)).toThrow();
  expect(() => prepareWindows(series, 2, 0)).toThrow();     // 검증 0개
  expect(() => prepareWindows(series, 4, 0.2)).toThrow();   // 윈도우 2개뿐
});

test('예측 행은 표시용으로 반올림하고, 지표는 반올림 전 값으로 계산한다', () => {
  const rows = buildPredictionRows([100, 110, 108], [102, 108, 110], 5);
  expect(rows.map((r) => r.index)).toEqual([5, 6, 7]);
  expect(rows[1]).toMatchObject({ diff: -2, direction_ok: true });
  expect(rows[2].direction_ok).toBe(false); // 실제는 하락, 예측은 상승

  const { metrics, raw } = computeMetrics([100, 110, 108], [102, 108, 110], 10, 20);
  expect(metrics).toMatchObject({ mae: 2, rmse: 2, dirAcc: 50, accuracy: 80, trainSize: 20, testSize: 3 });
  expect(raw.mse).toBe(4);

  const tiny = computeMetrics([0.101, 0.2], [0.104, 0.2], 1, 1);
  expect(tiny.raw.mse).toBeGreaterThan(0);  // 소수 둘째 자리 반올림으로 오차가 사라지지 않음
});

test('minMax와 파라미터 범위 확인', () => {
  expect(minMax([3, -1, 7])).toEqual({ min: -1, max: 7 });
  const controls = [{ key: 'a', label: 'A', type: 'number', min: 1, max: 5 }, { key: 'b', label: 'B', type: 'select' }];
  expect(findInvalidParam(controls, { a: 3 })).toBeUndefined();
  expect(findInvalidParam(controls, { a: NaN })).toBe('A');
  expect(findInvalidParam(controls, { a: 0 })).toBe('A');
});
