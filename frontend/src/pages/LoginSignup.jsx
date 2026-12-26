import React, { useContext, useState } from 'react'
import { Navigate, useLocation } from 'react-router-dom';
import { ShopContext } from '../Context/ShopContext';
import './CSS/LoginSignup.css';
import loginimage from '../assets/login_image.png';
const LoginSignup = () => {
  const { user, signup, login } = useContext(ShopContext);
  const from = useLocation().state?.from || '/';
  const [isLogin, setIsLogin] = useState(false);
  const [details, setDetails] = useState({ name: '', email: '', password: '' });
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);

  const change = (e) => setDetails({ ...details, [e.target.name]: e.target.value });

  const switchForm = () => {
    setIsLogin(!isLogin);
    setError('');
  };

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    setSending(true);
    const { name, email, password } = details;
    try {
      await (isLogin ? login({ email, password }) : signup({ name, email, password }));
    } catch (problem) {
      setError(problem.message);
      setSending(false);
    }
  };

  if (user) {
    return <Navigate to={from} replace/>;
  }
  return (
    <div className='loginsignup'>
      <div className="loginsignup-wrapper">
      <img src={loginimage} alt="Signup Visual" className="loginsignup-image" />
      <form className="loginsignup-container" onSubmit={submit}>
        <h1>{isLogin ? 'Login' : 'Signup'}</h1>
        <div className="loginsignup-fields">
          {!isLogin && <input type="text" name='name' placeholder='Your Name:' value={details.name} onChange={change} autoComplete='name' maxLength={100} required/>}
          <input type='email' name='email' placeholder='Email Address:' value={details.email} onChange={change} autoComplete='email' required/>
          <input type='password' name='password' placeholder='Password:' value={details.password} onChange={change} autoComplete={isLogin ? 'current-password' : 'new-password'} minLength={isLogin ? undefined : 8} required/>
        </div>
        <button disabled={sending}>Continue</button>
        {error && <p className='shop-message' role='alert'>{error}</p>}
        <p className="loginsignup-login">{isLogin ? 'New here?' : 'Already have an account?'} <span onClick={switchForm}>{isLogin ? 'Signup Here' : 'Login Here'}</span></p>
        {!isLogin && <div className="loginsignup-agree">
          <input type="checkbox" name='agree' required/>
          <p>By Continuing,I agrree to the terms of  use & privacy</p>
        </div>}
      </form>
      </div>
    </div>
  )
}

export default LoginSignup
