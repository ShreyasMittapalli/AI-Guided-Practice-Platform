import React, { useState } from 'react'
import { Icon, GoogleMark } from './Icons'
import LearningArt from './LearningArt'

const roles = [
  { id: 'student', label: 'Student' },
  { id: 'teacher', label: 'Teacher' },
  { id: 'parent', label: 'Parent' },
]

function App() {
  const [role, setRole] = useState('student')
  const [method, setMethod] = useState('phone')
  const [showPassword, setShowPassword] = useState(false)
  const [notice, setNotice] = useState('')
  const [noticeTone, setNoticeTone] = useState('info')
  const [helpOpen, setHelpOpen] = useState(false)
  const [phone, setPhone] = useState('')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [mustChangePassword, setMustChangePassword] = useState(false)
  const [accessToken, setAccessToken] = useState('')
  const [loading, setLoading] = useState(false)

  function showNotice(message, tone = 'info') {
    setNotice(message)
    setNoticeTone(tone)
  }
  function changeRole(next) {
    setRole(next)
    setMethod('phone')
    setShowPassword(false)
    setNotice('')
    setNoticeTone('info')
    setPhone('')
    setUsername('')
    setPassword('')
    setNewPassword('')
    setConfirmPassword('')
    setMustChangePassword(false)
    setAccessToken('')
    setLoading(false)
  }
  async function signInWithPhone(event) {
    event.preventDefault()
    setNotice('')
    setLoading(true)
    try {
      const response = await fetch('/api/v1/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ phone, password, role: role.toUpperCase() }),
      })
      const body = await response.json().catch(() => null)
      if (!response.ok) {
        showNotice(body?.detail || 'Unable to sign in. Check your phone number and password.', 'error')
        return
      }
      setAccessToken(body.accessToken)
      if (body.user?.mustChangePassword) {
        setMustChangePassword(true)
        showNotice('For your first sign-in, choose a new password.', 'info')
      } else {
        setPassword('')
        showNotice(`Signed in as ${body.user.fullName} (${body.user.role.toLowerCase()}).`, 'success')
      }
    } catch {
      showNotice('Could not reach the server. Please try again.', 'error')
    } finally {
      setLoading(false)
    }
  }
  async function signInStudent(event) {
    event.preventDefault()
    setNotice('')
    setLoading(true)
    try {
      const response = await fetch('/api/v1/auth/student/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ username, password }),
      })
      const body = await response.json().catch(() => null)
      if (!response.ok) {
        showNotice(body?.detail || 'Unable to sign in. Check your username and password.', 'error')
        return
      }
      setAccessToken(body.accessToken)
      if (body.user?.mustChangePassword) {
        setMustChangePassword(true)
        showNotice('For your first sign-in, choose a new password.', 'info')
      } else {
        setPassword('')
        showNotice(`Signed in as ${body.user.fullName} (student).`, 'success')
      }
    } catch {
      showNotice('Could not reach the server. Please try again.', 'error')
    } finally {
      setLoading(false)
    }
  }
  async function changePassword(event) {
    event.preventDefault()
    if (!newPassword || !confirmPassword) {
      showNotice('Enter and confirm your new password.', 'error')
      return
    }
    if (newPassword !== confirmPassword) {
      showNotice('New passwords do not match.', 'error')
      return
    }
    setNotice('')
    setLoading(true)
    try {
      const response = await fetch('/api/v1/auth/password', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${accessToken}`,
        },
        credentials: 'include',
        body: JSON.stringify({ currentPassword: password, newPassword }),
      })
      const body = await response.json().catch(() => null)
      if (!response.ok) {
        showNotice(body?.detail || 'Unable to change password. Please try again.', 'error')
        return
      }
      setAccessToken(body.accessToken)
      setMustChangePassword(false)
      setPassword('')
      setNewPassword('')
      setConfirmPassword('')
      setUsername('')
      showNotice(`Password updated. Signed in as ${body.user.fullName} (${body.user.role.toLowerCase()}).`, 'success')
    } catch {
      showNotice('Could not reach the server. Please try again.', 'error')
    } finally {
      setLoading(false)
    }
  }

  return <div className="app-shell">
    <header className="site-header">
      <div className="brand">
        <div className="brand-mark"><Icon name="book" size={27}/></div>
        <div><div className="brand-name">Guided Practice</div><div className="brand-caption">AI learning platform</div></div>
      </div>
      <div className="portal-tag"><Icon name="school" size={17}/><span>School portal</span></div>
    </header>

    <main className="main-content">
      <section className="login-card" aria-label="School portal sign in">
        <aside className="story-panel">
          <div className="story-pattern" aria-hidden="true"/>
          <div className="story-content">
            <div className="eyebrow"><span className="eyebrow-line"/> GUIDED LEARNING</div>
            <h1>Every step is<br/>progress.</h1>
            <p>Practice with purpose, build confidence, and learn at your own pace.</p>
            <LearningArt/>
            <div className="story-footer"><span className="story-dot"/> A space for curious minds</div>
          </div>
        </aside>

        <section className="form-panel">
          <div className="form-content">
            <div className="section-kicker"><span/> SCHOOL WORKSPACE</div>
            <h2>Welcome back</h2>
            <p className="intro">Choose your role to continue to your learning space.</p>

            <div className="role-tabs" role="group" aria-label="Choose your role">
              {roles.map(item => <button key={item.id} type="button"
                className={role === item.id ? 'role-tab selected' : 'role-tab'}
                aria-pressed={role === item.id} onClick={() => changeRole(item.id)}>
                <Icon name={item.id} size={20}/><span>{item.label}</span>
              </button>)}
            </div>

            {mustChangePassword ?
              <form key="change-password" className="sign-in-form" onSubmit={changePassword}>
                <p className="form-hint">First sign-in: choose a new password different from the one you just used.</p>
                <label htmlFor="new-password">New password</label>
                <div className="input-wrap"><Icon name="lock" size={19}/><input id="new-password" name="newPassword" type={showPassword ? 'text' : 'password'} placeholder="Enter a new password" autoComplete="new-password" value={newPassword} onChange={e => setNewPassword(e.target.value)} required/>
                  <button className="icon-button" type="button" aria-label={showPassword ? 'Hide password' : 'Show password'} onClick={() => setShowPassword(!showPassword)}><Icon name="eye" size={19}/></button>
                </div>
                <label htmlFor="confirm-password">Confirm password</label>
                <div className="input-wrap"><Icon name="lock" size={19}/><input id="confirm-password" name="confirmPassword" type={showPassword ? 'text' : 'password'} placeholder="Confirm your new password" autoComplete="new-password" value={confirmPassword} onChange={e => setConfirmPassword(e.target.value)} required/></div>
                <button className="primary-button" type="submit" disabled={loading}>{loading ? 'Saving…' : 'Save new password'}</button>
              </form> :
              role === 'student' ?
              <form key="student" className="sign-in-form" onSubmit={signInStudent}>
                <label htmlFor="username">Username</label>
                <div className="input-wrap"><Icon name="user" size={19}/><input id="username" name="username" placeholder="Enter your username" autoComplete="username" value={username} onChange={e => setUsername(e.target.value)} required/></div>
                <label htmlFor="password">Password</label>
                <div className="input-wrap"><Icon name="lock" size={19}/><input id="password" name="password" type={showPassword ? 'text' : 'password'} placeholder="Enter your password" autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} required/>
                  <button className="icon-button" type="button" aria-label={showPassword ? 'Hide password' : 'Show password'} onClick={() => setShowPassword(!showPassword)}><Icon name="eye" size={19}/></button>
                </div>
                <button className="primary-button" type="submit" disabled={loading}>{loading ? 'Signing in…' : 'Sign in as student'} {!loading && <Icon name="arrow" size={20}/>}</button>
              </form>
              : <div className="sign-in-form">
              <div className="method-switch" role="group" aria-label="Sign-in method">
                <button type="button" className={method === 'google' ? 'active' : ''} onClick={() => {setMethod('google'); setNotice(''); setNoticeTone('info')}}>Google</button>
                <button type="button" className={method === 'phone' ? 'active' : ''} onClick={() => {setMethod('phone'); setNotice(''); setNoticeTone('info')}}>Phone</button>
              </div>
              {method === 'google' ? <button type="button" className="google-button" onClick={() => showNotice('Google sign-in will be connected later.')}><GoogleMark/> Continue with Google</button> :
                <form className="phone-form" onSubmit={signInWithPhone}>
                  <label htmlFor="phone">Phone number</label>
                  <div className="input-wrap"><Icon name="phone" size={19}/><input id="phone" name="phone" type="tel" placeholder="Include country code" autoComplete="tel" value={phone} onChange={e => setPhone(e.target.value)} required/></div>
                  <label htmlFor="phone-password">Password</label>
                  <div className="input-wrap"><Icon name="lock" size={19}/><input id="phone-password" name="password" type={showPassword ? 'text' : 'password'} placeholder="Enter your password" autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} required/>
                    <button className="icon-button" type="button" aria-label={showPassword ? 'Hide password' : 'Show password'} onClick={() => setShowPassword(!showPassword)}><Icon name="eye" size={19}/></button>
                  </div>
                  <p className="form-hint">Use the phone number registered with your school.</p>
                  <button className="primary-button" type="submit" disabled={loading}>{loading ? 'Signing in…' : `Sign in as ${role}`} {!loading && <Icon name="arrow" size={20}/>}</button>
                </form>}
            </div>}

            {notice && <p className={`notice ${noticeTone}`} role="status">{notice}</p>}
            <div className="help-area">
              <button type="button" className="help-button" aria-expanded={helpOpen} onClick={() => setHelpOpen(!helpOpen)}>
                <Icon name="help" size={18}/> Need help signing in?
              </button>
              {helpOpen && <p className="help-copy">Contact your teacher or school administrator for help with your account.</p>}
            </div>
          </div>
        </section>
      </section>
    </main>

    <footer className="site-footer"><span>Guided Practice</span><span className="footer-divider"/> <span>School learning workspace</span></footer>
  </div>
}
export default App
