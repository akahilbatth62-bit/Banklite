import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api, ApiError } from '../api/client';
import { Alert } from '../components/Alert';
import { TextField } from '../components/Field';
import { passwordProblems } from '../utils/format';

export function RegisterPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState({ firstName: '', lastName: '', email: '', password: '', confirm: '' });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [serverError, setServerError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const update = (field: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setForm((f) => ({ ...f, [field]: e.target.value }));

  const validate = () => {
    const next: Record<string, string> = {};
    if (!form.firstName.trim()) next.firstName = 'First name is required';
    if (!form.lastName.trim()) next.lastName = 'Last name is required';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) next.email = 'Enter a valid email address';
    const pw = passwordProblems(form.password);
    if (pw.length) next.password = `Password needs: ${pw.join(', ').toLowerCase()}`;
    if (form.password !== form.confirm) next.confirm = 'Passwords do not match';
    return next;
  };

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setServerError(null);
    const found = validate();
    setErrors(found);
    if (Object.keys(found).length) return;
    setSubmitting(true);
    try {
      await api.register({ firstName: form.firstName.trim(), lastName: form.lastName.trim(), email: form.email.trim(), password: form.password });
      navigate('/login', { state: { registered: form.email.trim() } });
    } catch (err) {
      if (err instanceof ApiError) {
        setErrors(err.fieldErrors);
        setServerError(err.message);
      } else {
        setServerError('Registration failed. Please try again.');
      }
      setSubmitting(false);
    }
  };

  const checklist = passwordProblems(form.password);
  return (
    <div className="auth-card">
      <h1>Open a BankLite account</h1>
      <p>You'll get a chequing and a savings account instantly.</p>
      {serverError && <Alert kind="error" testId="register-error">{serverError}</Alert>}
      <form onSubmit={onSubmit} noValidate aria-label="Register">
        <div className="grid-2">
          <TextField id="firstName" label="First name" autoComplete="given-name" value={form.firstName} onChange={update('firstName')} error={errors.firstName} />
          <TextField id="lastName" label="Last name" autoComplete="family-name" value={form.lastName} onChange={update('lastName')} error={errors.lastName} />
        </div>
        <TextField id="email" label="Email" type="email" autoComplete="email" value={form.email} onChange={update('email')} error={errors.email} />
        <TextField id="password" label="Password" type="password" autoComplete="new-password" value={form.password}
                   onChange={update('password')} error={errors.password}
                   hint={<span data-testid="password-rules">8+ characters with upper &amp; lower case, a digit and a special character.
                     {form.password && (checklist.length ? ` Still needed: ${checklist.join(', ').toLowerCase()}.` : ' ✓ Strong password')}</span>} />
        <TextField id="confirm" label="Confirm password" type="password" autoComplete="new-password" value={form.confirm} onChange={update('confirm')} error={errors.confirm} />
        <button type="submit" className="btn btn--primary btn--block" disabled={submitting} data-testid="register-submit">
          {submitting ? 'Creating account…' : 'Create account'}
        </button>
      </form>
      <p className="auth-card__footer">Already a customer? <Link to="/login">Sign in</Link></p>
    </div>
  );
}
