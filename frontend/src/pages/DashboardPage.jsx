import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { dashboardApi } from '../api/services';
import { getErrorMessage } from '../api/client';
import { Badge, BarList } from '../components/UiParts';
import { ISSUE_PRIORITIES, ISSUE_STATUSES, formatDateTime, formatLabel } from '../utils/format';

const STATUS_COLORS = {
  OPEN: '#2563eb',
  IN_PROGRESS: '#d97706',
  IN_REVIEW: '#7c3aed',
  RESOLVED: '#059669',
  CLOSED: '#64748b'
};

const PRIORITY_COLORS = {
  LOW: '#64748b',
  MEDIUM: '#2563eb',
  HIGH: '#ea580c',
  CRITICAL: '#dc2626'
};

export default function DashboardPage() {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    dashboardApi
      .overview()
      .then(setData)
      .catch((err) => setError(getErrorMessage(err, 'Failed to load dashboard')))
      .finally(() => setLoading(false));
  }, []);

  if (loading) return <div className="spinner">Loading dashboard analytics...</div>;
  if (error) return <div className="alert alert-error">{error}</div>;

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">Dashboard</h1>
          <p className="page-subtitle">Backend-aggregated metrics across your projects.</p>
        </div>
        <Link to="/projects" className="btn btn-primary">
          Go to Projects
        </Link>
      </div>

      <div className="stats-grid">
        <div className="stat-card">
          <div className="stat-label">Projects</div>
          <div className="stat-value">{data.totalProjects}</div>
        </div>
        <div className="stat-card">
          <div className="stat-label">Total Issues</div>
          <div className="stat-value">{data.totalIssues}</div>
        </div>
        <div className="stat-card">
          <div className="stat-label">Open</div>
          <div className="stat-value" style={{ color: '#2563eb' }}>{data.openIssues}</div>
        </div>
        <div className="stat-card">
          <div className="stat-label">In Progress</div>
          <div className="stat-value" style={{ color: '#d97706' }}>{data.inProgressIssues}</div>
        </div>
        <div className="stat-card">
          <div className="stat-label">Resolved</div>
          <div className="stat-value" style={{ color: '#059669' }}>{data.resolvedIssues}</div>
        </div>
        <div className="stat-card">
          <div className="stat-label">Assigned to Me</div>
          <div className="stat-value">{data.assignedToMeCount}</div>
        </div>
      </div>

      <div className="two-col">
        <div className="card">
          <h2 className="card-title">Issues by Status</h2>
          <BarList data={data.issuesByStatus} order={ISSUE_STATUSES} colorMap={STATUS_COLORS} />
        </div>
        <div className="card">
          <h2 className="card-title">Issues by Priority</h2>
          <BarList data={data.issuesByPriority} order={ISSUE_PRIORITIES} colorMap={PRIORITY_COLORS} />
        </div>
      </div>

      <div className="two-col">
        <div className="card">
          <h2 className="card-title">Assigned to Me</h2>
          {data.assignedToMe.length === 0 ? (
            <div className="empty-state">No issues assigned to you yet.</div>
          ) : (
            <div className="feed-list">
              {data.assignedToMe.map((issue) => (
                <Link
                  key={issue.id}
                  to={`/projects/${issue.projectId}/issues/${issue.id}`}
                  className="feed-item"
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8 }}>
                    <strong>{issue.title}</strong>
                    <span className="key-chip">{issue.projectKey}</span>
                  </div>
                  <div className="actions-row" style={{ marginTop: 6 }}>
                    <Badge value={issue.status} />
                    <Badge value={issue.priority} />
                  </div>
                </Link>
              ))}
            </div>
          )}
        </div>

        <div className="card">
          <h2 className="card-title">Recent Activity</h2>
          {data.recentActivity.length === 0 ? (
            <div className="empty-state">No recent activity yet.</div>
          ) : (
            <div className="feed-list">
              {data.recentActivity.map((item) => (
                <div key={item.id} className="feed-item">
                  <div className="text-sm">
                    <strong>{item.actorName}</strong> · {item.description}
                  </div>
                  <div className="feed-meta">
                    {formatLabel(item.activityType)} · {formatDateTime(item.createdAt)}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
