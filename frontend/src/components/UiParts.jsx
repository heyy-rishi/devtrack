import { formatLabel } from '../utils/format';

export function Badge({ value }) {
  if (!value) return <span className="muted">—</span>;
  return <span className={`badge badge-${value}`}>{formatLabel(value)}</span>;
}

export function BarList({ data, order, colorMap }) {
  const max = Math.max(1, ...order.map((k) => data?.[k] || 0));
  return (
    <div>
      {order.map((key) => {
        const count = data?.[key] || 0;
        const pct = Math.round((count / max) * 100);
        return (
          <div className="bar-row" key={key}>
            <span className="bar-label">{formatLabel(key)}</span>
            <div className="bar-track">
              <div
                className="bar-fill"
                style={{ width: `${pct}%`, background: colorMap?.[key] || 'var(--primary)' }}
              />
            </div>
            <span className="bar-count">{count}</span>
          </div>
        );
      })}
    </div>
  );
}
