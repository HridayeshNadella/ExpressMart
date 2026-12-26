import React, { useContext } from 'react'
import './Navbar.css';
import logo from '../../assets/logo.png';
import cartIcon from '../../assets/cart_icon.png';
import { Link, useLocation } from 'react-router-dom';
import { money } from '../../money';
import { ShopContext } from '../../Context/ShopContext';
const Navbar = () => {
  const { pathname } = useLocation();
  const { user, balance, logout, getTotalCartItems } = useContext(ShopContext);
  return (
    <div className="Navbar">
      <div className="nav-logo">
        <img src={logo} alt="" />
        <p>EXPRESS MART</p>
      </div>
      <ul className='nav-menu'>
       <li><Link style={{textDecoration:'none',color: 'inherit'}} to='/'>SHOP</Link> {pathname==="/"?<hr/>:<></>}</li>
       <li><Link style={{textDecoration:'none',color: 'inherit'}} to='/men'>MEN</Link> {pathname==="/men"?<hr/>:<></>}</li>
       <li><Link style={{textDecoration:'none',color: 'inherit'}} to='/women'>WOMEN</Link> {pathname==="/women"?<hr/>:<></>}</li>
       <li><Link style={{textDecoration:'none',color: 'inherit'}} to='/kids'>KIDS</Link> {pathname==="/kids"?<hr/>:<></>}</li>
       {user && <li><Link style={{textDecoration:'none',color: 'inherit'}} to='/orders'>MY ORDERS</Link> {pathname==="/orders"?<hr/>:<></>}</li>}
      </ul>
      <div className="nav-login-cart">
        {balance !== null && <p className='nav-balance' title='Demo money, not real money'>Demo money <b>{money(balance)}</b></p>}
        {user ? <button onClick={logout}>Logout</button> : <Link to='/login'><button>Login</button></Link>}
        <Link to='/cart'><img src={cartIcon} alt=""></img></Link>
        <div className="nav-cart-count">{getTotalCartItems()}</div>
      </div>
    </div>
  )
}

export default Navbar;
