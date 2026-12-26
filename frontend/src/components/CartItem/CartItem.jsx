import React, { useRef, useState } from 'react';
import './CartItem.css';
import { useContext } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { MAX_QUANTITY, ShopContext } from '../../Context/ShopContext';
import Countdown from '../Countdown/Countdown';
import Price from '../Price/Price';
import { money } from '../../money';
import remove_icon from '../../assets/cart_cross_icon.png';

const CartItem = () => {
  const { getProducts, cartItems, cartError, changeQuantity, removeFromCart, checkout, user, balance, getTotalCartAmount, getTotalCartItems,
    promo, expiredPromo, applyPromo, removePromo, withPromo, getDiscountedCartAmount } = useContext(ShopContext);
  const navigate = useNavigate();
  const [message, setMessage] = useState(null); // { text, success }
  const [code, setCode] = useState('');
  const [promoError, setPromoError] = useState('');
  const [checking, setChecking] = useState(false);
  const ordering = useRef(false); // stops a double click from ordering twice

  const showError = (error) => setMessage({ text: error.message });

  const remove = (id, size) => {
    setMessage(null);
    removeFromCart(id, size).catch(showError);
  };

  const change = (id, size, amount) => {
    setMessage(null);
    changeQuantity(id, size, amount).catch(showError);
  };

  const submitPromo = async (event) => {
    event.preventDefault();
    setPromoError('');
    if (!code.trim()) {
      setPromoError('Enter a promo code first');
      return;
    }
    setChecking(true);
    try {
      await applyPromo(code.trim());
      setCode('');
    } catch (error) {
      setPromoError(error.message);
    } finally {
      setChecking(false);
    }
  };

  const placeOrder = async () => {
    if (ordering.current) return;
    setMessage(null);
    if (!user) {
      if (getTotalCartItems() === 0) setMessage({ text: 'Your cart is empty' });
      else navigate('/login', { state: { from: '/cart' } });
      return;
    }
    ordering.current = true;
    try {
      const order = await checkout();
      setMessage({ text: `Thank you! Order #${order.id} is placed. You paid ${money(order.paid)} with demo money.`, success: true });
    } catch (error) {
      showError(error);
    } finally {
      ordering.current = false;
    }
  };

  const fullTotal = getTotalCartAmount();
  const total = getDiscountedCartAmount();

  return (
    <div className='cartitem'>
      <div className="cartitems-header">
        <p>Products</p>
        <p>Title</p>
        <p>Price</p>
        <p>Quantity</p>
        <p>Total</p>
        <p>Remove</p>
      </div>
      <hr />
      {cartItems.map(({ productId, size, quantity }) => {
        const [e] = getProducts([productId]);
        if (e) {
          return (
            <div key={`${e.id} ${size}`} className="cartitems-row">
              <img src={e.image} alt="" className='cartitem-product-image' />
              <p className='cartitem-name'>{e.name}<span className='cartitem-size'>Size: {size}</span></p>
              <p><Price full={e.new_price} now={withPromo(e.new_price)}/></p>
              <div className='cartitem-quantity' role='group' aria-label={`Quantity of ${e.name}, size ${size}`}>
                <button aria-label='One less' disabled={quantity <= 1} onClick={() => change(e.id, size, -1)}>−</button>
                <span aria-live='polite'>{quantity}</span>
                <button aria-label='One more' disabled={quantity >= MAX_QUANTITY} onClick={() => change(e.id, size, 1)}>+</button>
              </div>
              <p><Price full={quantity * e.new_price} now={quantity * withPromo(e.new_price)}/></p>
              <img
                className='cartitem-remove-icon'
                src={remove_icon}
                alt='Remove from cart'
                onClick={() => remove(e.id, size)}
              />
            </div>
          );
        }
        return null;
      })}
      <div className="cartitems-down">
        <div className="cartitems-total">
          <h1>Cart Totals</h1>
          <div>
            <div className="cartitems-total-item">
              <p>Subtotal</p>
              <p>{money(fullTotal)}</p>
            </div>
            <hr />
            {promo && (
              <>
                <div className="cartitems-total-items">
                  <p>Discount ({promo.code}, {promo.percent}% off)</p>
                  <p className='cartitems-balance'>−{money(Math.round((fullTotal - total) * 100) / 100)}</p>
                </div>
                <hr />
              </>
            )}
            <div className="cartitems-total-items">
              <p>Shipping Fee</p>
              <p>Free</p>
            </div>
            <hr />
            <div className="cartitems-total-items">
              <h3>Total</h3>
              <h3><Price full={fullTotal} now={total}/></h3>
            </div>
            {balance !== null && (
              <>
                <hr />
                <div className="cartitems-total-items">
                  <p>Your demo money</p>
                  <p className='cartitems-balance'>{money(balance)}</p>
                </div>
              </>
            )}
          </div>
          <button onClick={placeOrder}>PROCEED TO CHECKOUT</button>
          {(message || cartError) && (
            <p className={message?.success ? 'shop-message success' : 'shop-message'} role='alert'>
              {message?.text || cartError} {message?.success && <Link to='/orders'>See my orders</Link>}
            </p>
          )}
        </div>
        <div className="cartitems-promocode">
          <p>If you have a promo code ,Enter it here</p>
          <form className="cartitems-promobox" onSubmit={submitPromo}>
            <input type="text" placeholder='promo code' aria-label='Promo code' autoComplete='off' maxLength={50} value={code}
              onChange={(e) => { setCode(e.target.value); setPromoError(''); }}/>
            <button disabled={checking}>Submit</button>
          </form>
          {promoError && <p className='shop-message' role='alert'>{promoError}</p>}
          {promo && (
            <p className='shop-message success'>
              <span role='status'>{promo.code} applied: {promo.percent}% off</span>
              {' '}· <Countdown until={promo.expiresAt}/> left <button onClick={removePromo}>Remove</button>
            </p>
          )}
          {expiredPromo && !promoError && (
            <p className='shop-message' role='status'>{expiredPromo} has expired. Type it again to use it.</p>
          )}
        </div>
      </div>
    </div>
  );
};

export default CartItem;
