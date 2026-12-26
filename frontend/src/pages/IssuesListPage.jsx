import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { issuesApi, projectsApi } from '../api/services';
import { getErrorMessage } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Badge } from '../components/UiParts';
import { ISSUE_PRIORITIES, ISSUE_STATUSES, ISSUE_TYPES, formatDate, formatLabel } from '../utils/format';

export default function IssuesListPage() {
  const { projectId } = useParams();
  const { user } = useAuth();

  const [project, setProject] = useState(null);
  const [members, setMembers] = useState([]);
  const [pageData, setPageData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [filters, setFilters] = useState({
    search: '',
    status: '',
    priority: '',
    issueType: '',
    assigneeId: '',
    sort: 'createdAt,desc'
  });
  const [page, setPage] = useState(0);

  useEffect(() => {
    Promise.all([projectsApi.get(projectId), projectsApi.members(projectId)])
      .then(([proj, mems]) => {
        setProject(proj);
        setMembers(mems);
      })
      .catch((err) => setError(getErrorMessage(err)));
  }, [projectId]);

  const loadIssues = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const params = { page, size: 15, sort: filters.sort };
      if (filters.search.trim()) params.search = filters.search.trim();
      if (filters.status) params.status = filters.status;
      if (filters.priority) params.priority = filters.priority;
      if (filters.issueType) params.issueType = filters.issueType;
      if (filters.assigneeId) params.assigneeId = filters.assigneeId;

      const data = await issuesApi.list(projectId, params);
      setPageData(data);
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to load issues'));
    } finally {
      setLoading(false);
    }
  }, [projectId, page, filters]);

  useEffect(() => {
    loadIssues();
  }, [loadIssues]);

  const updateFilter = (key, value) => {
    setPage(0);
    setFilters((prev) => ({ ...prev, [key]: value }));
  };

  const canCreate =
    project?.status === 'ACTIVE' &&
    (project?.myRole === 'PROJECT_MANAGER' ||
      project?.myRole === 'DEVELOPER' ||
      user?.globalRole === 'ADMIN');

  return (
    <div>
      <Link to={`/projects/${projectId}`} className="breadcrumb">
        ← Back to {project?.name || 'Project'}
      </Link>

      <div className="page-header">
        <div>
          <h1 className="page-title">{project?.projectKey ? `${project.projectKey} Issues` : 'Issues'}</h1>
          <p className="page-subtitle">Filter, search, sort, and track work items in this project.</p>
        </div>
        {canCreate && (
          <Link to={`/projects/${projectId}/issues/new`} className="btn btn-primary">
            + New Issue
          </Link>
        )}
      </div>

      <div className="card" style={{ marginBottom: 18 }}>
        <div className="filter-bar">
          <input
            type="text"
            placeholder="Search title or description..."
            value={filters.search}
            onChange={(e) => updateFilter('search', e.target.value)}
            style={{ padding: '9px 12px', border: '1px solid #cbd5e1', borderRadius: 8 }}
          />
          <select
            value={filters.status}
            onChange={(e) => updateFilter('status', e.target.value)}
            style={{ padding: '9px 10px', border: '1px solid #cbd5e1', borderRadius: 8 }}
          >
            <option value="">All Statuses</option>
            {ISSUE_STATUSES.map((s) => (
              <option key={s} value={s}>{formatLabel(s)}</option>
            ))}
          </select>
          <select
            value={filters.priority}
            onChange={(e) => updateFilter('priority', e.target.value)}
            style={{ padding: '9px 10px', border: '1px solid #cbd5e1', borderRadius: 8 }}
          >
            <option value="">All Priorities</option>
            {ISSUE_PRIORITIES.map((p) => (
              <option key={p} value={p}>{formatLabel(p)}</option>
            ))}
          </select>
          <select
            value={filters.assigneeId}
            onChange={(e) => updateFilter('assigneeId', e.target.value)}
            style={{ padding: '9px 10px', border: '1px solid #cbd5e1', borderRadius: 8 }}
          >
            <option value="">All Assignees</option>
            {members.map((m) => (
              <option key={m.userId} value={m.userId}>{m.name}</option>
            ))}
          </select>
          <select
            value={filters.sort}
            onChange={(e) => updateFilter('sort', e.target.value)}
            style={{ padding: '9px 10px', border: '1px solid #cbd5e1', borderRadius: 8 }}
          >
            <option value="createdAt,desc">Newest First</option>
            <option value="updatedAt,desc">Recently Updated</option>
            <option value="createdAt,asc">Oldest First</option>
            <option value="dueDate,asc">Due Date</option>
            <option value="title,asc">Title (A–Z)</option>
          </select>
        </div>

        <div className="actions-row">
          <select
            value={filters.issueType}
            onChange={(e) => updateFilter('issueType', e.target.value)}
            style={{ padding: '6px 10px', border: '1px solid #cbd5e1', borderRadius: 8, fontSize: '0.84rem' }}
          >
            <option value="">All Types</option>
            {ISSUE_TYPES.map((t) => (
              <option key={t} value={t}>{formatLabel(t)}</option>
            ))}
          </select>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => {
              setPage(0);
              setFilters({
                search: '',
                status: '',
                priority: '',
                issueType: '',
                assigneeId: '',
                sort: 'createdAt,desc'
              });
            }}
          >
            Reset Filters
          </button>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <div className="card">
        {loading ? (
          <div className="spinner">Loading issues...</div>
        ) : !pageData || pageData.content.length === 0 ? (
          <div className="empty-state">No issues match your current filters.</div>
        ) : (
          <>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Issue</th>
                    <th>Type</th>
                    <th>Priority</th>
                    <th>Status</th>
                    <th>Assignee</th>
                    <th>Due Date</th>
                  </tr>
                </thead>
                <tbody>
                  {pageData.content.map((issue) => (
                    <tr key={issue.id}>
                      <td>
                        <Link
                          to={`/projects/${projectId}/issues/${issue.id}`}
                          style={{ color: 'var(--primary)', fontWeight: 600 }}
                        >
                          #{issue.id} · {issue.title}
                        </Link>
                      </td>
                      <td>{formatLabel(issue.issueType)}</td>
                      <td><Badge value={issue.priority} /></td>
                      <td><Badge value={issue.status} /></td>
                      <td>{issue.assigneeName || <span className="muted">Unassigned</span>}</td>
                      <td>{formatDate(issue.dueDate)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="pagination">
              <span>
                Page {pageData.page.number + 1} of {Math.max(1, pageData.page.totalPages)} ·{' '}
                {pageData.page.totalElements} issue(s)
              </span>
              <div className="actions-row">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={page === 0}
                  onClick={() => setPage((p) => p - 1)}
                >
                  Previous
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={page + 1 >= pageData.page.totalPages}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                </button>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
