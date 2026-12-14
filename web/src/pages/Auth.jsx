import React, { useState } from 'react'; import { Link, useNavigate } from 'react-router-dom'; import { api, tokens } from '../api.js'; import { useMe } from '../App.jsx'; import { Err } from '../ui.jsx';
export function Login() {
  const [f, setF] = useState({ email: '', password: '' }), [e, setE] = useState(''), [m, setM] = useState(''), nav = useNavigate(), { loadMe } = useMe();
  const submit = async (ev) => { ev.preventDefault(); setE(''); try { tokens.set(await api('/auth/login', { method: 'POST', body: f })); await loadMe(); nav('/app'); } catch (x) { setE(x.message); } };
  const reset = async () => { if (!f.email) return setE('Enter your email first.'); await api('/auth/reset-password', { method: 'POST', body: { email: f.email } }).catch(() => {}); setM('If the account exists, a reset email was sent.'); };
  return (<div className="auth"><h1>Log in</h1><Err e={e} />{m && <p className="ok">{m}</p>}
    <form onSubmit={submit}><label>Email<input type="email" required autoComplete="username" value={f.email} onChange={x => setF({ ...f, email: x.target.value })} /></label>
      <label>Password<input type="password" required autoComplete="current-password" value={f.password} onChange={x => setF({ ...f, password: x.target.value })} /></label>
      <button className="btn">Log in</button></form>
    <p className="small"><button className="link" onClick={reset}>Reset password</button> · <Link to="/register">Create account</Link></p></div>);
}
export function Register() {
  const [f, setF] = useState({ email: '', password: '' }), [e, setE] = useState(''), [m, setM] = useState('');
  const submit = async (ev) => { ev.preventDefault(); setE(''); try { setM((await api('/auth/register', { method: 'POST', body: f })).message); } catch (x) { setE(x.message); } };
  return (<div className="auth"><h1>Create account</h1><Err e={e} />{m ? <p className="ok">{m}</p> :
    <form onSubmit={submit}><label>Email<input type="email" required autoComplete="username" value={f.email} onChange={x => setF({ ...f, email: x.target.value })} /></label>
      <label>Password<input type="password" required minLength={10} autoComplete="new-password" value={f.password} onChange={x => setF({ ...f, password: x.target.value })} /><small>10+ characters with upper case, lower case and a number.</small></label>
      <p className="small">Creating an account does not give anyone access to your device. By continuing you accept the <Link to="/terms">terms</Link> and <Link to="/privacy">privacy policy</Link>.</p>
      <button className="btn">Create account</button></form>}
    <p className="small"><Link to="/login">I already have an account</Link></p></div>);
}
