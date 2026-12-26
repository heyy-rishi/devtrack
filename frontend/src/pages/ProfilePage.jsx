import { useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { authApi } from '../api/services';
import { getErrorMessage } from '../api/client';
import { Badge } from '../components/UiParts';
import { formatDateTime } from '../utils/format';

export default function ProfilePage() {
  const { user, refreshUser, logout } = useAuth();
  const [form, setForm] = useState({ name: user?.name || '', bio: user?.bio || '' });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    setSaving(true);
    try {
      const updated = await authApi.updateProfile(form);
      refreshUser(updated);
      setSuccess('Profile updated successfully.');
    } catch (err) {
      setError(getErrorMessage(err, 'Failed to update profile'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">Profile</h1>
          <p className="page-subtitle">Manage your account information.</p>
        </div>
        <button type="button" className="btn btn-secondary" onClick={logout}>
          Log Out (Invalidate Tokens)
        </button>
      </div>

      <div className="card" style={{ maxWidth: 640 }}>
        <div className="actions-row" style={{ marginBottom: 18 }}>
          <Badge value={user?.globalRole} />
          <span className="muted text-sm">{user?.email}</span>
        </div>

        {error && <div className="alert alert-error">{error}</div>}
        {success && <div className="alert alert-success">{success}</div>}

        <form className="form-stack" onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="profile-name">Full Name</label>
            <input
              id="profile-name"
              required
              minLength={2}
              maxLength={100}
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
            />
          </div>

          <div className="field">
            <label htmlFor="profile-bio">Bio</label>
            <textarea
              id="profile-bio"
              maxLength={500}
              value={form.bio}
              onChange={(e) => setForm({ ...form, bio: e.target.value })}
              placeholder="Software engineer working on..."
            />
          </div>

          <div className="text-sm muted">
            Member since {formatDateTime(user?.createdAt)}
          </div>

          <div className="actions-row">
            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? 'Saving...' : 'Save Profile'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
