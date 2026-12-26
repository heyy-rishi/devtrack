import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { dashboardApi, projectsApi } from '../api/services';
import { getErrorMessage } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Badge } from '../components/UiParts';
import { PROJECT_ROLES, formatDateTime, formatLabel } from '../utils/format';

export default function ProjectDetailsPage() {
  const { projectId } = useParams();
  const { user } = useAuth();

  const [project, setProject] = useState(null);
  const [stats, setStats] = useState(null);
  const [members, setMembers] = useState([]);
  const [activities, setActivities] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const [editing, setEditing] = useState(false);
  const [editForm, setEditForm] = useState({ name: '', description: '' });
  const [memberForm, setMemberForm] = useState({ email: '', role: 'DEVELOPER' });

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [proj, dash, mems, acts] = await Promise.all([
        projectsApi.get(projectId),
        dashboardApi.project(projectId),
        projectsApi.members(projectId),
        projectsApi.activities(projectId, { page: 0, size: 10 })
      ]);
      setProject(proj);
      setStats(dash);
      setMembers(mems);
      setActivities(acts.content || []);
      setEditForm({ name: proj.name, description: proj.description || '' });
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to load project details'));
    } finally {
      setLoading(false);
    }
  }, [projectId]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const canManage =
    (project?.myRole === 'PROJECT_MANAGER' || user?.globalRole === 'ADMIN') &&
    project?.status === 'ACTIVE';

  const handleUpdate = async (e) => {
    e.preventDefault();
    setError('');
    setMessage('');
    try {
      await projectsApi.update(projectId, editForm);
      setEditing(false);
      setMessage('Project updated.');
      await loadAll();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleArchive = async () => {
    if (!window.confirm('Archive this project? Existing issues and logs stay read-only.')) return;
    setError('');
    try {
      await projectsApi.archive(projectId);
      setMessage('Project archived.');
      await loadAll();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleAddMember = async (e) => {
    e.preventDefault();
    setError('');
    setMessage('');
    try {
      await projectsApi.addMember(projectId, memberForm);
      setMemberForm({ email: '', role: 'DEVELOPER' });
      setMessage('Member added to project.');
      await loadAll();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleRoleChange = async (userId, role) => {
    setError('');
    try {
      await projectsApi.updateMemberRole(projectId, userId, role);
      await loadAll();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleRemoveMember = async (userId) => {
    setError('');
    try {
      await projectsApi.removeMember(projectId, userId);
      await loadAll();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  if (loading) return <div className="spinner">Loading project...</div>;
  if (!project) return <div className="alert alert-error">{error || 'Project not found.'}</div>;

  return (
    <div>
      <Link to="/projects" className="breadcrumb">← Back to Projects</Link>

      <div className="page-header">
        <div>
          <div className="actions-row" style={{ marginBottom: 6 }}>
            <span className="key-chip">{project.projectKey}</span>
            <Badge value={project.status} />
            {project.myRole && <Badge value={project.myRole} />}
          </div>
          <h1 className="page-title">{project.name}</h1>
          <p className="page-subtitle">{project.description || 'No description provided.'}</p>
        </div>

        <div className="actions-row">
          <Link to={`/projects/${projectId}/issues`} className="btn btn-primary">
            View Issues
          </Link>
          {canManage && (
            <>
              <button type="button" className="btn btn-secondary" onClick={() => setEditing((v) => !v)}>
                {editing ? 'Cancel Edit' : 'Edit'}
              </button>
              <button type="button" className="btn btn-danger" onClick={handleArchive}>
                Archive
              </button>
            </>
          )}
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {message && <div className="alert alert-success">{message}</div>}

      {editing && (
        <div className="card" style={{ marginBottom: 18 }}>
          <h2 className="card-title">Edit Project</h2>
          <form className="form-stack" onSubmit={handleUpdate}>
            <div className="field">
              <label htmlFor="edit-name">Project Name</label>
              <input
                id="edit-name"
                required
                minLength={2}
                maxLength={120}
                value={editForm.name}
                onChange={(e) => setEditForm({ ...editForm, name: e.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="edit-desc">Description</label>
              <textarea
                id="edit-desc"
                value={editForm.description}
                onChange={(e) => setEditForm({ ...editForm, description: e.target.value })}
              />
            </div>
            <div className="actions-row">
              <button type="submit" className="btn btn-primary">Save Changes</button>
            </div>
          </form>
        </div>
      )}

      {stats && (
        <div className="stats-grid">
          <div className="stat-card">
            <div className="stat-label">Total Issues</div>
            <div className="stat-value">{stats.totalIssues}</div>
          </div>
          <div className="stat-card">
            <div className="stat-label">Open</div>
            <div className="stat-value" style={{ color: '#2563eb' }}>{stats.openIssues}</div>
          </div>
          <div className="stat-card">
            <div className="stat-label">In Progress</div>
            <div className="stat-value" style={{ color: '#d97706' }}>{stats.inProgressIssues}</div>
          </div>
          <div className="stat-card">
            <div className="stat-label">Resolved</div>
            <div className="stat-value" style={{ color: '#059669' }}>{stats.resolvedIssues}</div>
          </div>
        </div>
      )}

      <div className="two-col">
        <div className="card">
          <h2 className="card-title">Team Members ({members.length})</h2>
          {canManage && (
            <form className="actions-row" onSubmit={handleAddMember} style={{ marginBottom: 14 }}>
              <input
                type="email"
                required
                placeholder="teammate@devtrack.io"
                value={memberForm.email}
                onChange={(e) => setMemberForm({ ...memberForm, email: e.target.value })}
                style={{ flex: 1, minWidth: 160, padding: '8px 10px', border: '1px solid #cbd5e1', borderRadius: 8 }}
              />
              <select
                value={memberForm.role}
                onChange={(e) => setMemberForm({ ...memberForm, role: e.target.value })}
                style={{ padding: '8px 10px', border: '1px solid #cbd5e1', borderRadius: 8 }}
              >
                {PROJECT_ROLES.map((r) => (
                  <option key={r} value={r}>{formatLabel(r)}</option>
                ))}
              </select>
              <button type="submit" className="btn btn-primary btn-sm">Add</button>
            </form>
          )}

          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Member</th>
                  <th>Role</th>
                  {canManage && <th />}
                </tr>
              </thead>
              <tbody>
                {members.map((m) => (
                  <tr key={m.userId}>
                    <td>
                      <strong>{m.name}</strong>
                      <div className="muted text-sm">{m.email}</div>
                    </td>
                    <td>
                      {canManage ? (
                        <select
                          value={m.role}
                          onChange={(e) => handleRoleChange(m.userId, e.target.value)}
                          style={{ padding: '4px 8px', borderRadius: 6, border: '1px solid #cbd5e1' }}
                        >
                          {PROJECT_ROLES.map((r) => (
                            <option key={r} value={r}>{formatLabel(r)}</option>
                          ))}
                        </select>
                      ) : (
                        <Badge value={m.role} />
                      )}
                    </td>
                    {canManage && (
                      <td style={{ textAlign: 'right' }}>
                        <button
                          type="button"
                          className="btn btn-danger btn-sm"
                          onClick={() => handleRemoveMember(m.userId)}
                        >
                          Remove
                        </button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        <div className="card">
          <h2 className="card-title">Recent Project Activity</h2>
          {activities.length === 0 ? (
            <div className="empty-state">No activity recorded yet.</div>
          ) : (
            <div className="feed-list">
              {activities.map((a) => (
                <div key={a.id} className="feed-item">
                  <div className="text-sm">
                    <strong>{a.actorName}</strong> · {a.description}
                  </div>
                  <div className="feed-meta">
                    {formatLabel(a.activityType)} · {formatDateTime(a.createdAt)}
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
