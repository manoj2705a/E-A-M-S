
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { loginEmployee } from '../../services/authService';
import '../../styles/module.css';

export default function EmployeeLogin() {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const navigate = useNavigate();

  async function submit(event) {
    event.preventDefault();
    setError('');

    const normalizedEmail = email.trim();

    if (!normalizedEmail || !password) {
      setError('Enter your email and password.');
      return;
    }

    try {
      setLoading(true);

      await loginEmployee(normalizedEmail, password);

      navigate('/employee/dashboard', { replace: true });
    } catch (err) {
      const responseData = err.response?.data;

      setError(
        responseData?.message ||
        responseData?.error ||
        err.message ||
        'Invalid email or password.'
      );
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="eams-auth-page">
      <section className="eams-auth-art">
        <div className="eams-brand">
          <span>E</span>
          <div>
            EAMS
            <small>EMPLOYEE MANAGEMENT</small>
          </div>
        </div>

        <div>
          <p className="eams-eyebrow">EMPLOYEE PORTAL</p>

          <h1>
            Your workday,
            <br />
            <i>made simpler.</i>
          </h1>

          <p>
            Access your profile, attendance and workplace information
            in one place.
          </p>
        </div>
      </section>

      <section className="eams-auth-side">
        <form className="eams-auth-card" onSubmit={submit}>
          <p className="eams-eyebrow">WELCOME BACK</p>

          <h2>Employee sign in</h2>

          <p className="eams-muted">
            Sign in with your company account.
          </p>

          <label htmlFor="employee-email">Email address</label>

          <input
            id="employee-email"
            type="email"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            placeholder="name@company.com"
            autoComplete="username"
            maxLength={150}
            required
          />

          <label htmlFor="employee-password">Password</label>

          <input
            id="employee-password"
            type="password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            placeholder="Enter password"
            autoComplete="current-password"
            maxLength={72}
            required
          />

          {error && (
            <div className="eams-error" role="alert">
              {error}
            </div>
          )}

          <button
            type="submit"
            className="eams-button"
            disabled={loading}
          >
            {loading ? 'Signing in...' : 'Login'}
          </button>

          <p className="eams-auth-foot">
            New employee?{' '}
            <Link to="/employee/register">Register here</Link>
          </p>

          <p className="eams-auth-foot">
            HR team? <Link to="/hr/login">HR login</Link>
          </p>
        </form>
      </section>
    </main>
  );
}
