import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '../api.js'
import { useAuth } from '../auth.jsx'
import PasswordInput from '../PasswordInput.jsx'

const SUPERVISOR_EMAIL = 'chaman@apiit.lk'

export default function RegisterPage() {
  const { register } = useAuth()
  const navigate = useNavigate()
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [setupCode, setSetupCode] = useState('')
  const [error, setError] = useState('')
  const [pending, setPending] = useState(false)
  const [submitted, setSubmitted] = useState(false)
  const isSupervisorRegistration = email.trim().toLowerCase() === SUPERVISOR_EMAIL

  async function onSubmit(event) {
    event.preventDefault()
    setError('')
    if (password.length < 8) {
      setError('Password must be at least 8 characters')
      return
    }
    setPending(true)
    try {
      const result = await register({
        name: name.trim(),
        email: email.trim(),
        password,
        setupCode: isSupervisorRegistration ? setupCode : undefined,
      })
      if (result.token) {
        navigate('/', { replace: true })
      } else {
        setSubmitted(true)
      }
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not create the account')
    } finally {
      setPending(false)
    }
  }

  return (
    <div className="gate">
      <section className="gate-copy">
        <p className="eyebrow">Research Assistant Management</p>
        <h1>Create an account</h1>
        <p>The approved supervisor email is assigned the supervisor role automatically.</p>
      </section>
      <form className="card" onSubmit={onSubmit}>
        <h2>{submitted ? 'Request submitted' : 'Register'}</h2>
        {submitted ? (
          <>
            <p className="form-note" role="status">
              Your research assistant account is awaiting supervisor approval. You can sign in once it has been approved.
            </p>
            <p className="form-note"><Link to="/sign-in">Go to sign in</Link></p>
          </>
        ) : (
          <>
            {error ? <p className="form-error" role="alert">{error}</p> : null}
            <label>
              Name
              <input
                value={name}
                onChange={(event) => setName(event.target.value)}
                autoComplete="name"
                required
                maxLength={150}
              />
            </label>
            <label>
              Email
              <input
                type="email"
                value={email}
                onChange={(event) => setEmail(event.target.value)}
                autoComplete="email"
                required
              />
            </label>
            {isSupervisorRegistration ? (
              <>
                <label htmlFor="register-setup-code">
                  One-time setup code
                </label>
                <PasswordInput
                  id="register-setup-code"
                  visibilityLabel="setup code"
                  value={setupCode}
                  onChange={(event) => setSetupCode(event.target.value)}
                  autoComplete="off"
                  required
                />
              </>
            ) : null}
            <label htmlFor="register-password">
              Password
            </label>
            <PasswordInput
              id="register-password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              autoComplete="new-password"
              minLength={8}
              required
            />
            <button className="primary" type="submit" disabled={pending}>
              {pending ? 'Creating account…' : 'Create account'}
            </button>
            <p className="form-note">
              Already registered? <Link to="/sign-in">Sign in</Link>
            </p>
          </>
        )}
      </form>
    </div>
  )
}
