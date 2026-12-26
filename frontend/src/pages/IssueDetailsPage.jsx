import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { issuesApi, projectsApi } from '../api/services';
import { getErrorMessage } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { Badge } from '../components/UiParts';
import {
  ISSUE_PRIORITIES,
  ISSUE_STATUSES,
  formatDate,
  formatDateTime,
  formatLabel
} from '../utils/format';

export default function IssueDetailsPage() {
  const { projectId, issueId } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();

  const [project, setProject] = useState(null);
  const [members, setMembers] = useState([]);
  const [issue, setIssue] = useState(null);
  const [comments, setComments] = useState([]);
  const [activities, setActivities] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [newComment, setNewComment] = useState('');
  const [editingCommentId, setEditingCommentId] = useState(null);
  const [editingContent, setEditingContent] = useState('');

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [proj, mems, iss, cmts, acts] = await Promise.all([
        projectsApi.get(projectId),
        projectsApi.members(projectId),
        issuesApi.get(projectId, issueId),
        issuesApi.comments(projectId, issueId),
        issuesApi.activities(projectId, issueId, { page: 0, size: 20 })
      ]);
      setProject(proj);
      setMembers(mems);
      setIssue(iss);
      setComments(cmts);
      setActivities(acts.content || []);
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to load issue'));
    } finally {
      setLoading(false);
    }
  }, [projectId, issueId]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const isActive = project?.status === 'ACTIVE';
  const isManager = project?.myRole === 'PROJECT_MANAGER' || user?.globalRole === 'ADMIN';
  const isDeveloper = project?.myRole === 'DEVELOPER';
  const canEdit =
    isActive &&
    (isManager ||
      (isDeveloper && (issue?.reporterId === user?.id || issue?.assigneeId === user?.id)));
  const canComment = isActive && (isManager || isDeveloper);

  const handleQuickUpdate = async (fn) => {
    setError('');
    try {
      await fn();
      await loadAll();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleDeleteIssue = async () => {
    if (!window.confirm('Delete this issue permanently?')) return;
    setError('');
    try {
      await issuesApi.remove(projectId, issueId);
      navigate(`/projects/${projectId}/issues`);
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleAddComment = async (e) => {
    e.preventDefault();
    if (!newComment.trim()) return;
    setError('');
    try {
      await issuesApi.addComment(projectId, issueId, newComment);
      setNewComment('');
      await loadAll();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleSaveCommentEdit = async (commentId) => {
    setError('');
    try {
      await issuesApi.updateComment(projectId, issueId, commentId, editingContent);
      setEditingCommentId(null);
      setEditingContent('');
      await loadAll();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleDeleteComment = async (commentId) => {
    setError('');
    try {
      await issuesApi.deleteComment(projectId, issueId, commentId);
      await loadAll();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  if (loading) return <div className="spinner">Loading issue details...</div>;
  if (!issue) return <div className="alert alert-error">{error || 'Issue not found.'}</div>;

  return (
    <div>
      <Link to={`/projects/${projectId}/issues`} className="breadcrumb">
        ← Back to {issue.projectKey} Issues
      </Link>

      <div className="page-header">
        <div>
          <div className="actions-row" style={{ marginBottom: 6 }}>
            <span className="key-chip">{issue.projectKey}-{issue.id}</span>
            <Badge value={issue.status} />
            <Badge value={issue.priority} />
            <span className="badge">{formatLabel(issue.issueType)}</span>
            <span className="muted text-sm">v{issue.version}</span>
          </div>
          <h1 className="page-title">{issue.title}</h1>
          <p className="page-subtitle">
            Reported by {issue.reporterName} · Updated {formatDateTime(issue.updatedAt)}
          </p>
        </div>

        <div className="actions-row">
          {canEdit && (
            <Link to={`/projects/${projectId}/issues/${issueId}/edit`} className="btn btn-secondary">
              Edit Issue
            </Link>
          )}
          {isManager && isActive && (
            <button type="button" className="btn btn-danger" onClick={handleDeleteIssue}>
              Delete
            </button>
          )}
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <div className="two-col">
        <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
          <div className="card">
            <h2 className="card-title">Description</h2>
            <p style={{ margin: 0, whiteSpace: 'pre-wrap', lineHeight: 1.6 }}>
              {issue.description || 'No description provided.'}
            </p>
          </div>

          <div className="card">
            <h2 className="card-title">Comments ({comments.length})</h2>
            {comments.length === 0 ? (
              <div className="empty-state" style={{ padding: '16px 0' }}>No comments yet.</div>
            ) : (
              <div className="feed-list" style={{ marginBottom: 14 }}>
                {comments.map((c) => {
                  const isAuthor = c.authorId === user?.id;
                  const canDelete = isActive && (isAuthor || isManager);
                  return (
                    <div key={c.id} className="comment-item">
                      <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8 }}>
                        <strong>{c.authorName}</strong>
                        <span className="muted text-sm">{formatDateTime(c.createdAt)}</span>
                      </div>

                      {editingCommentId === c.id ? (
                        <div className="form-stack" style={{ marginTop: 8 }}>
                          <textarea
                            value={editingContent}
                            onChange={(e) => setEditingContent(e.target.value)}
                            style={{ padding: 8, border: '1px solid #cbd5e1', borderRadius: 8 }}
                          />
                          <div className="actions-row">
                            <button
                              type="button"
                              className="btn btn-primary btn-sm"
                              onClick={() => handleSaveCommentEdit(c.id)}
                            >
                              Save
                            </button>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => setEditingCommentId(null)}
                            >
                              Cancel
                            </button>
                          </div>
                        </div>
                      ) : (
                        <p style={{ margin: '8px 0 0', whiteSpace: 'pre-wrap' }}>{c.content}</p>
                      )}

                      {editingCommentId !== c.id && (isAuthor || canDelete) && (
                        <div className="actions-row" style={{ marginTop: 10 }}>
                          {isAuthor && isActive && (
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => {
                                setEditingCommentId(c.id);
                                setEditingContent(c.content);
                              }}
                            >
                              Edit
                            </button>
                          )}
                          {canDelete && (
                            <button
                              type="button"
                              className="btn btn-danger btn-sm"
                              onClick={() => handleDeleteComment(c.id)}
                            >
                              Delete
                            </button>
                          )}
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            )}

            {canComment && (
              <form className="form-stack" onSubmit={handleAddComment}>
                <div className="field">
                  <label htmlFor="new-comment">Add a comment</label>
                  <textarea
                    id="new-comment"
                    required
                    value={newComment}
                    onChange={(e) => setNewComment(e.target.value)}
                    placeholder="Share an update, question, or technical note..."
                  />
                </div>
                <div className="actions-row">
                  <button type="submit" className="btn btn-primary btn-sm">Post Comment</button>
                </div>
              </form>
            )}
          </div>
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
          <div className="card">
            <h2 className="card-title">Details</h2>
            <div className="form-stack">
              <div className="field">
                <label htmlFor="quick-status">Status</label>
                {canEdit ? (
                  <select
                    id="quick-status"
                    value={issue.status}
                    onChange={(e) =>
                      handleQuickUpdate(() =>
                        issuesApi.updateStatus(projectId, issueId, {
                          status: e.target.value,
                          version: issue.version
                        })
                      )
                    }
                  >
                    {ISSUE_STATUSES.map((s) => (
                      <option key={s} value={s}>{formatLabel(s)}</option>
                    ))}
                  </select>
                ) : (
                  <Badge value={issue.status} />
                )}
              </div>

              <div className="field">
                <label htmlFor="quick-priority">Priority</label>
                {canEdit ? (
                  <select
                    id="quick-priority"
                    value={issue.priority}
                    onChange={(e) =>
                      handleQuickUpdate(() =>
                        issuesApi.updatePriority(projectId, issueId, {
                          priority: e.target.value,
                          version: issue.version
                        })
                      )
                    }
                  >
                    {ISSUE_PRIORITIES.map((p) => (
                      <option key={p} value={p}>{formatLabel(p)}</option>
                    ))}
                  </select>
                ) : (
                  <Badge value={issue.priority} />
                )}
              </div>

              <div className="field">
                <label htmlFor="quick-assignee">Assignee</label>
                {isManager && isActive ? (
                  <select
                    id="quick-assignee"
                    value={issue.assigneeId || ''}
                    onChange={(e) =>
                      handleQuickUpdate(() =>
                        issuesApi.assign(projectId, issueId, {
                          assigneeId: e.target.value ? Number(e.target.value) : null,
                          version: issue.version
                        })
                      )
                    }
                  >
                    <option value="">Unassigned</option>
                    {members.map((m) => (
                      <option key={m.userId} value={m.userId}>{m.name}</option>
                    ))}
                  </select>
                ) : (
                  <span>{issue.assigneeName || 'Unassigned'}</span>
                )}
              </div>

              <div className="text-sm">
                <strong>Due Date:</strong> {formatDate(issue.dueDate)}
              </div>
              <div className="text-sm">
                <strong>Created:</strong> {formatDateTime(issue.createdAt)}
              </div>
            </div>
          </div>

          <div className="card">
            <h2 className="card-title">Activity History</h2>
            {activities.length === 0 ? (
              <div className="empty-state" style={{ padding: '14px 0' }}>No history yet.</div>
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
    </div>
  );
}
