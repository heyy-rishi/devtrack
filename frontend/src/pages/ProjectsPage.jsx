import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { projectsApi } from '../api/services';
import { getErrorMessage } from '../api/client';
import { Badge } from '../components/UiParts';

export default function ProjectsPage() {
  const [pageData, setPageData] = useState(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [showCreate, setShowCreate] = useState(false);
  const [form, setForm] = useState({ name: '', projectKey: '', description: '' });
  const [creating, setCreating] = useState(false);
  const [formError, setFormError] = useState('');

  const loadProjects = useCallback(async (pageIndex = page) => {
    setLoading(true);
    setError('');
    try {
      const data = await projectsApi.list({ page: pageIndex, size: 12 });
      setPageData(data);
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to load projects'));
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    loadProjects(page);
  }, [page, loadProjects]);

  const handleCreate = async (e) => {
    e.preventDefault();
    setFormError('');
    setCreating(true);
    try {
      await projectsApi.create(form);
      setForm({ name: '', projectKey: '', description: '' });
      setShowCreate(false);
      setPage(0);
      await loadProjects(0);
    } catch (err) {
      setFormError(getErrorMessage(err, 'Could not create project'));
    } finally {
      setCreating(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">Projects</h1>
          <p className="page-subtitle">Browse projects you belong to or start a new workspace.</p>
        </div>
        <button type="button" className="btn btn-primary" onClick={() => setShowCreate((v) => !v)}>
          {showCreate ? 'Cancel' : '+ New Project'}
        </button>
      </div>

      {showCreate && (
        <div className="card" style={{ marginBottom: 20 }}>
          <h2 className="card-title">Create Project</h2>
          {formError && <div className="alert alert-error">{formError}</div>}
          <form className="form-stack" onSubmit={handleCreate}>
            <div className="form-grid">
              <div className="field">
                <label htmlFor="proj-name">Project Name</label>
                <input
                  id="proj-name"
                  required
                  minLength={2}
                  maxLength={120}
                  value={form.name}
                  onChange={(e) => setForm({ ...form, name: e.target.value })}
                  placeholder="DevTrack Core"
                />
              </div>
              <div className="field">
                <label htmlFor="proj-key">Project Key</label>
                <input
                  id="proj-key"
                  required
                  minLength={2}
                  maxLength={16}
                  value={form.projectKey}
                  onChange={(e) => setForm({ ...form, projectKey: e.target.value.toUpperCase() })}
                  placeholder="DEV"
                />
              </div>
            </div>
            <div className="field">
              <label htmlFor="proj-desc">Description</label>
              <textarea
                id="proj-desc"
                value={form.description}
                onChange={(e) => setForm({ ...form, description: e.target.value })}
                placeholder="What is this project about?"
              />
            </div>
            <div className="actions-row">
              <button type="submit" className="btn btn-primary" disabled={creating}>
                {creating ? 'Creating...' : 'Create Project'}
              </button>
            </div>
          </form>
        </div>
      )}

      {error && <div className="alert alert-error">{error}</div>}

      {loading ? (
        <div className="spinner">Loading projects...</div>
      ) : !pageData || pageData.content.length === 0 ? (
        <div className="card empty-state">
          <p>No projects yet. Click <strong>+ New Project</strong> to create your first one.</p>
        </div>
      ) : (
        <>
          <div className="project-grid">
            {pageData.content.map((proj) => (
              <Link key={proj.id} to={`/projects/${proj.id}`} className="card project-card">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <span className="key-chip">{proj.projectKey}</span>
                  <Badge value={proj.status} />
                </div>
                <h3 style={{ margin: '2px 0 0', fontSize: '1.1rem' }}>{proj.name}</h3>
                <p className="muted text-sm" style={{ margin: 0, flex: 1 }}>
                  {proj.description || 'No description provided.'}
                </p>
                <div className="actions-row" style={{ justifyContent: 'space-between', marginTop: 6 }}>
                  <span className="text-sm muted">Owner: {proj.ownerName}</span>
                  {proj.myRole && <Badge value={proj.myRole} />}
                </div>
              </Link>
            ))}
          </div>

          {pageData.page?.totalPages > 1 && (
            <div className="pagination">
              <span>
                Page {pageData.page.number + 1} of {pageData.page.totalPages} ({pageData.page.totalElements} total)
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
          )}
        </>
      )}
    </div>
  );
}
