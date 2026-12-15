import { useState } from 'react'

export default function PasswordInput({ visibilityLabel = 'password', ...inputProps }) {
  const [visible, setVisible] = useState(false)

  return (
    <span className="password-input">
      <input {...inputProps} type={visible ? 'text' : 'password'} />
      <button
        className="password-visibility"
        type="button"
        aria-label={`${visible ? 'Hide' : 'Show'} ${visibilityLabel}`}
        aria-pressed={visible}
        onClick={() => setVisible((current) => !current)}
      >
        {visible ? 'Hide' : 'Show'}
      </button>
    </span>
  )
}
