
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import api from '../../services/api';

const INITIAL_FORM_VALUES = {
  employeeName: '',
  employeeId: '',
  email: '',
  phoneNumber: '',
  department: '',
  password: '',
};

const FORM_FIELDS = [
  {
    name: 'employeeName',
    label: 'Employee Name',
    type: 'text',
    placeholder: 'e.g. Aarav Sharma',
    autoComplete: 'name',
    maxLength: 100,
  },
  {
    name: 'employeeId',
    label: 'Employee ID',
    type: 'text',
    placeholder: 'e.g. EMP1024',
    helperText: 'Alphanumeric characters only (2–50 characters).',
    maxLength: 50,
  },
  {
    name: 'email',
    label: 'Email Address',
    type: 'email',
    placeholder: 'e.g. aarav.sharma@company.com',
    autoComplete: 'email',
    maxLength: 150,
  },
  {
    name: 'phoneNumber',
    label: 'Phone Number',
    type: 'tel',
    prefix: '+91',
    placeholder: 'e.g. 9876543210',
    helperText: 'Enter a 10-digit Indian mobile number starting with 6, 7, 8, or 9.',
    inputMode: 'numeric',
    maxLength: 10,
  },
  {
    name: 'department',
    label: 'Department',
    type: 'text',
    placeholder: 'e.g. Engineering',
    maxLength: 100,
  },
  {
    name: 'password',
    label: 'Password',
    type: 'password',
    placeholder: 'Enter a password',
    autoComplete: 'new-password',
    maxLength: 72,
  },
];

const FIELD_VALIDATORS = {
  employeeName(value) {
    const v = value.trim();
    if (!v) return 'Employee name is required.';
    if (v.length < 2) return 'Employee name must be at least 2 characters.';
    if (v.length > 100) return 'Employee name must not exceed 100 characters.';
    if (!/^[A-Za-z][A-Za-z\s.'-]*$/.test(v)) {
      return 'Employee name may only contain letters, spaces, dots, hyphens, or apostrophes.';
    }
    return '';
  },

  employeeId(value) {
    const v = value.trim();
    if (!v) return 'Employee ID is required.';
    if (v.length < 2 || v.length > 50) {
      return 'Employee ID must be between 2 and 50 characters.';
    }
    if (!/^[A-Za-z0-9]+$/.test(v)) {
      return 'Employee ID must contain letters and numbers only.';
    }
    return '';
  },

  email(value) {
    const v = value.trim();
    if (!v) return 'Email address is required.';
    if (v.length > 150) return 'Email address must not exceed 150 characters.';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(v)) {
      return 'Enter a valid email address.';
    }
    return '';
  },

  phoneNumber(value) {
    const v = value.trim();
    if (!v) return 'Indian mobile number is required.';
    if (!/^\d+$/.test(v)) return 'Phone number must contain digits only.';
    if (!/^[6-9]/.test(v)) {
      return 'Indian mobile number must start with 6, 7, 8, or 9.';
    }
    if (v.length !== 10) {
      return 'Indian mobile number must be exactly 10 digits.';
    }
    return '';
  },

  department(value) {
    const v = value.trim();
    if (!v) return 'Department is required.';
    if (v.length < 2 || v.length > 100) {
      return 'Department must be between 2 and 100 characters.';
    }
    if (!/^[A-Za-z][A-Za-z\s&/-]*$/.test(v)) {
      return 'Department may only contain letters, spaces, &, /, or hyphens.';
    }
    return '';
  },

  password(value) {
    if (!value) return 'Password is required.';
    if (value.length < 8 || value.length > 72) {
      return 'Password must be between 8 and 72 characters.';
    }
    return '';
  },
};

function validateAllFields(values) {
  const nextErrors = {};

  for (const field of FORM_FIELDS) {
    const message = FIELD_VALIDATORS[field.name](values[field.name]);
    if (message) nextErrors[field.name] = message;
  }

  return nextErrors;
}

export default function EmployeeRegistration() {
  const navigate = useNavigate();

  const [values, setValues] = useState(INITIAL_FORM_VALUES);
  const [errors, setErrors] = useState({});
  const [touched, setTouched] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [serverError, setServerError] = useState('');

  const handleChange = (event) => {
    const { name, value } = event.target;

    setValues((prev) => ({ ...prev, [name]: value }));
    setServerError('');

    if (touched[name]) {
      setErrors((prev) => ({
        ...prev,
        [name]: FIELD_VALIDATORS[name](value),
      }));
    }
  };

  const handleBlur = (event) => {
    const { name, value } = event.target;

    setTouched((prev) => ({ ...prev, [name]: true }));
    setErrors((prev) => ({
      ...prev,
      [name]: FIELD_VALIDATORS[name](value),
    }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setServerError('');

    const allTouched = FORM_FIELDS.reduce((acc, field) => {
      acc[field.name] = true;
      return acc;
    }, {});

    setTouched(allTouched);

    const validationErrors = validateAllFields(values);
    setErrors(validationErrors);

    if (Object.keys(validationErrors).length > 0) {
      return;
    }

    const payload = {
      employeeName: values.employeeName.trim(),
      employeeId: values.employeeId.trim(),
      email: values.email.trim().toLowerCase(),
      phoneNumber: values.phoneNumber.trim(),
      department: values.department.trim(),
      password: values.password,
    };

    try {
      setSubmitting(true);

      await api.post('/api/auth/register', payload);

      navigate('/login', {
        replace: true,
        state: {
          message: 'Registration successful! Please log in.',
          email: payload.email,
        },
      });
    } catch (error) {
      setServerError(
        error.response?.data?.message ||
        error.response?.data?.error ||
        'Registration failed. Please check your details and try again.'
      );
    } finally {
      setSubmitting(false);
    }
  };

  const handleReset = () => {
    setValues(INITIAL_FORM_VALUES);
    setErrors({});
    setTouched({});
    setServerError('');
  };

  return (
    <div className="emp-reg-page">
      <style>{`
        .emp-reg-page {
          min-height: 100vh;
          display: flex;
          align-items: center;
          justify-content: center;
          padding: 2rem 1rem;
          background:
            radial-gradient(circle at top right, rgba(120,188,180,.08), transparent 42%),
            #262827;
          color: #f3f6f5;
        }

        .emp-reg-card {
          width: 100%;
          max-width: 560px;
          background: #121615;
          border: 1px solid #2b3230;
          border-top: 4px solid #78bcb4;
          border-radius: 16px;
          box-shadow: 0 2px 6px rgba(0,0,0,.3),
                      0 16px 36px rgba(0,0,0,.38);
          padding: 2rem;
        }

        .emp-reg-header { margin-bottom: 1.5rem; }

        .emp-reg-title {
          margin: 0 0 .35rem;
          font-size: 1.5rem;
          font-weight: 700;
          color: #78bcb4;
        }

        .emp-reg-subtitle {
          margin: 0;
          font-size: .92rem;
          color: #b4c0bc;
        }

        .emp-reg-banner {
          margin-bottom: 1.25rem;
          padding: .9rem 1rem;
          border-radius: 10px;
          background: rgba(120,188,180,.14);
          border: 1px solid rgba(120,188,180,.35);
          color: #a4dcd5;
          font-size: .9rem;
        }

        .emp-reg-error-banner {
          background: rgba(248,113,113,.12);
          border: 1px solid rgba(248,113,113,.4);
          color: #fca5a5;
        }

        .emp-reg-form {
          display: flex;
          flex-direction: column;
          gap: 1rem;
        }

        .emp-reg-field {
          display: flex;
          flex-direction: column;
          gap: .35rem;
        }

        .emp-reg-label {
          font-size: .88rem;
          font-weight: 600;
          color: #d6dfdc;
        }

        .emp-reg-required {
          color: #f87171;
          margin-left: .2rem;
        }

        .emp-reg-input {
          width: 100%;
          padding: .65rem .85rem;
          font-size: .95rem;
          font-family: inherit;
          color: #f3f6f5;
          background: #1a1f1e;
          border: 1px solid #353e3b;
          border-radius: 8px;
          outline: none;
          transition: border-color .15s ease, box-shadow .15s ease;
        }

        .emp-reg-input::placeholder { color: #70807b; }

        .emp-reg-input:focus {
          border-color: #78bcb4;
          box-shadow: 0 0 0 3px rgba(120,188,180,.2);
        }

        .emp-reg-input--error { border-color: #f87171; }

        .emp-reg-input-group {
          display: flex;
          align-items: stretch;
          width: 100%;
          border: 1px solid #353e3b;
          border-radius: 8px;
          background: #1a1f1e;
          overflow: hidden;
        }

        .emp-reg-input-group:focus-within {
          border-color: #78bcb4;
          box-shadow: 0 0 0 3px rgba(120,188,180,.2);
        }

        .emp-reg-input-group--error { border-color: #f87171; }

        .emp-reg-prefix {
          display: inline-flex;
          align-items: center;
          padding: 0 .8rem;
          background: #232726;
          border-right: 1px solid #353e3b;
          color: #78bcb4;
          font-size: .9rem;
          font-weight: 700;
          user-select: none;
        }

        .emp-reg-input-group .emp-reg-input {
          border: none;
          border-radius: 0;
          box-shadow: none;
        }

        .emp-reg-error {
          font-size: .8rem;
          color: #fca5a5;
        }

        .emp-reg-helper {
          font-size: .78rem;
          color: #93a19d;
        }

        .emp-reg-actions {
          display: flex;
          gap: .75rem;
          margin-top: .5rem;
        }

        .emp-reg-btn {
          flex: 1;
          padding: .72rem 1rem;
          font-size: .95rem;
          font-weight: 600;
          font-family: inherit;
          border-radius: 8px;
          cursor: pointer;
          border: 1px solid transparent;
        }

        .emp-reg-btn--submit {
          background: #78bcb4;
          color: #0e1514;
        }

        .emp-reg-btn--submit:hover { background: #92cfc8; }

        .emp-reg-btn--submit:disabled {
          opacity: .6;
          cursor: not-allowed;
        }

        .emp-reg-btn--reset {
          background: #232726;
          color: #f1f5f4;
          border-color: #363f3c;
        }

        .emp-reg-btn--reset:hover { background: #2d3331; }

        @media (max-width: 480px) {
          .emp-reg-card { padding: 1.25rem; }
        }
      `}</style>

      <section className="emp-reg-card" aria-labelledby="emp-reg-heading">
        <header className="emp-reg-header">
          <h1 id="emp-reg-heading" className="emp-reg-title">
            Employee Registration
          </h1>
          <p className="emp-reg-subtitle">
            Enter your employee details below to register for attendance tracking.
          </p>
        </header>

        {serverError && (
          <div className="emp-reg-banner emp-reg-error-banner" role="alert">
            {serverError}
          </div>
        )}

        <form className="emp-reg-form" onSubmit={handleSubmit} noValidate>
          {FORM_FIELDS.map((field) => {
            const errorMessage = touched[field.name] ? errors[field.name] : '';

            const inputElement = (
              <input
                id={field.name}
                name={field.name}
                type={field.type}
                value={values[field.name]}
                onChange={handleChange}
                onBlur={handleBlur}
                placeholder={field.placeholder}
                autoComplete={field.autoComplete}
                inputMode={field.inputMode}
                maxLength={field.maxLength}
                aria-invalid={Boolean(errorMessage)}
                aria-describedby={
                  errorMessage
                    ? `${field.name}-error`
                    : field.helperText
                      ? `${field.name}-helper`
                      : undefined
                }
                className={`emp-reg-input ${errorMessage ? 'emp-reg-input--error' : ''}`}
                required
              />
            );

            return (
              <div key={field.name} className="emp-reg-field">
                <label htmlFor={field.name} className="emp-reg-label">
                  {field.label}
                  <span className="emp-reg-required" aria-hidden="true">*</span>
                </label>

                {field.prefix ? (
                  <div className={`emp-reg-input-group ${errorMessage ? 'emp-reg-input-group--error' : ''}`}>
                    <span className="emp-reg-prefix">{field.prefix}</span>
                    {inputElement}
                  </div>
                ) : (
                  inputElement
                )}

                {errorMessage ? (
                  <span
                    id={`${field.name}-error`}
                    className="emp-reg-error"
                    role="alert"
                  >
                    {errorMessage}
                  </span>
                ) : (
                  field.helperText && (
                    <span
                      id={`${field.name}-helper`}
                      className="emp-reg-helper"
                    >
                      {field.helperText}
                    </span>
                  )
                )}
              </div>
            );
          })}

          <div className="emp-reg-actions">
            <button
              type="submit"
              className="emp-reg-btn emp-reg-btn--submit"
              disabled={submitting}
            >
              {submitting ? 'Registering...' : 'Register'}
            </button>

            <button
              type="button"
              className="emp-reg-btn emp-reg-btn--reset"
              onClick={handleReset}
              disabled={submitting}
            >
              Reset
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
