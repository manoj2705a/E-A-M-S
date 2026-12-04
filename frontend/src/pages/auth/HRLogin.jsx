import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { loginHR } from "../../services/authService";
import "../../styles/module.css";

export default function HRLogin() {
  const [email,setEmail]=useState(""); const [password,setPassword]=useState("");
  const [error,setError]=useState(""); const [loading,setLoading]=useState(false);
  const navigate=useNavigate();
  async function submit(e){e.preventDefault();setError("");if(!email.trim()||!password)return setError("Enter your email and password.");try{setLoading(true);await loginHR(email.trim(),password);navigate("/hr/dashboard");}catch(err){setError(err.message || "Unable to sign in.");}finally{setLoading(false);}}
  return <main className="eams-auth-page"><section className="eams-auth-art hr-art"><div className="eams-brand"><span>E</span><div>EAMS<small>PEOPLE PLATFORM</small></div></div><div><p className="eams-eyebrow">HR ADMINISTRATION</p><h1>Support your<br/><i>people.</i></h1><p>Manage employees, attendance, reports and access from one workspace.</p></div></section><section className="eams-auth-side"><form className="eams-auth-card" onSubmit={submit}><p className="eams-eyebrow">ADMINISTRATOR ACCESS</p><h2>HR sign in</h2><p className="eams-muted">Use your authorized HR credentials.</p><label>HR email address</label><input type="email" value={email} onChange={e=>setEmail(e.target.value)} placeholder="hr@company.com" required/><label>Password</label><input type="password" value={password} onChange={e=>setPassword(e.target.value)} placeholder="Enter password" required/>{error&&<div className="eams-error" role="alert">{error}</div>}<button className="eams-button" disabled={loading}>{loading?"Checking...":"Login as HR"}</button><p className="eams-auth-foot"><Link to="/login">← Back to employee login</Link></p></form></section></main>;
}
