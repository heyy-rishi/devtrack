import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { issuesApi, projectsApi } from '../api/services';
import { getErrorMessage } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { ISSUE_PRIORITIES, ISSUE_STATUSES, ISSUE_TYPES, formatLabel } from '../utils/format';

export default function IssueFormPage() {
  const { projectId, issueId } = useParams();
  const isEdit = Boolean(issueId);
  const navigate = useNavigate();
  const { user } = useAuth();

  const [project, setProject] = useState(null);
  const [members, setMembers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const [form, setForm] = useState({
    title: '',
    description: '',
    issueType: 'TASK',
    priority: 'MEDIUM',
    status: 'OPEN',
    assigneeId: '',
    dueDate: '',
    version: null
  });

  useEffect(() => {
    const requests = [projectsApi.get(projectId), projectsApi.members(projectId)];
    if (isEdit) {
      requests.push(issuesApi.get(projectId, issueId));
    }

    Promise.all(requests)
      .then(([proj, mems, issue]) => {
        setProject(proj);
        setMembers(mems);
        if (issue) {
          setForm({
            title: issue.title,
            description: issue.description || '',
            issueType: issue.issueType,
            priority: issue.priority,
            status: issue.status,
            assigneeId: issue.assigneeId ? String(issue.assigneeId) : '',
            dueDate: issue.dueDate || '',
            version: issue.version
          });
        }
      })
      .catch((err) => setError(getErrorMessage(err, 'Failed to load form data')))
      .finally(() => setLoading(false));
  }, [projectId, issueId, isEdit]);

  const canAssign = project?.myRole === 'PROJECT_MANAGER' || user?.globalRole === 'ADMIN';

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSaving(true);
    try {
      if (isEdit) {
        await issuesApi.update(projectId, issueId, {
          title: form.title,
          description: form.description,
          issueType: form.issueType,
          priority: form.priority,
          status: form.status,
          dueDate: form.dueDate || null,
          version: form.version
        });
        navigate(`/projects/${projectId}/issues/${issueId}`);
      } else {
        const payload = {
          title: form.title,
          description: form.description,
          issueType: form.issueType,
          priority: form.priority,
          dueDate: form.dueDate || null
        };
        if (canAssign && form.assigneeId) {
          payload.assigneeId = Number(form.assigneeId);
        }
        const created = await issuesApi.create(projectId, payload);
        navigate(`/projects/${projectId}/issues/${created.id}`);
      }
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to save issue'));
    } finally {
      setSaving(false);
    }
  };

  if (loading) return <div className="spinner">Loading issue form...</div>;

  return (
    <div>
      <Link
        to={isEdit ? `/projects/${projectId}/issues/${issueId}` : `/projects/${projectId}/issues`}
        className="breadcrumb"
      >
        ← Back
      </Link>

      <div className="page-header">
        <div>
          <h1 className="page-title">{isEdit ? `Edit Issue #${issueId}` : 'Create New Issue'}</h1>
          <p className="page-subtitle">
            {isEdit
              ? `Version ${form.version ?? 0} — optimistic locking prevents conflicting overwrites.`
              : `Project: ${project?.name || projectId}`}
          </p>
        </div>
      </div>

      <div className="card" style={{ maxWidth: 760 }}>
        {error && <div className="alert alert-error">{error}</div>}

        <form className="form-stack" onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="issue-title">Title</label>
            <input
              id="issue-title"
              required
              minLength={3}
              maxLength={200}
              value={form.title}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
              placeholder="Summarize the bug, task, or feature"
            />
          </div>

          <div className="field">
            <label htmlFor="issue-desc">Description</label>
            <textarea
              id="issue-desc"
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
              placeholder="Steps to reproduce, acceptance criteria, or technical context..."
              style={{ minHeight: 140 }}
            />
          </div>

          <div className="form-grid">
            <div className="field">
              <label htmlFor="issue-type">Type</label>
              <select
                id="issue-type"
                value={form.issueType}
                onChange={(e) => setForm({ ...form, issueType: e.target.value })}
              >
                {ISSUE_TYPES.map((t) => (
                  <option key={t} value={t}>{formatLabel(t)}</option>
                ))}
              </select>
            </div>

            <div className="field">
              <label htmlFor="issue-priority">Priority</label>
              <select
                id="issue-priority"
                value={form.priority}
                onChange={(e) => setForm({ ...form, priority: e.target.value })}
              >
                {ISSUE_PRIORITIES.map((p) => (
                  <option key={p} value={p}>{formatLabel(p)}</option>
                ))}
              </select>
            </div>

            {isEdit && (
              <div className="field">
                <label htmlFor="issue-status">Status</label>
                <select
                  id="issue-status"
                  value={form.status}
                  onChange={(e) => setForm({ ...form, status: e.target.value })}
                >
                  {ISSUE_STATUSES.map((s) => (
                    <option key={s} value={s}>{formatLabel(s)}</option>
                  ))}
                </select>
              </div>
            )}

            <div className="field">
              <label htmlFor="issue-due">Due Date</label>
              <input
                id="issue-due"
                type="date"
                value={form.dueDate}
                onChange={(e) => setForm({ ...form, dueDate: e.target.value })}
              />
            </div>

            {!isEdit && canAssign && (
              <div className="field">
                <label htmlFor="issue-assignee">Assignee (Project Members)</label>
                <select
                  id="issue-assignee"
                  value={form.assigneeId}
                  onChange={(e) => setForm({ ...form, assigneeId: e.target.value })}
                >
                  <option value="">Unassigned</option>
                  {members.map((m) => (
                    <option key={m.userId} value={m.userId}>
                      {m.name} ({formatLabel(m.role)})
                    </option>
                  ))}
                </select>
              </div>
            )}
          </div>

          <div className="actions-row">
            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? 'Saving...' : isEdit ? 'Save Changes' : 'Create Issue'}
            </button>
            <Link
              to={isEdit ? `/projects/${projectId}/issues/${issueId}` : `/projects/${projectId}/issues`}
              className="btn btn-secondary"
            >
              Cancel
            </Link>
          </div>
        </form>
      </div>
    </div>
  );
}
