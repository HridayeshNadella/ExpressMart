import React, { useRef, useState } from 'react';
import './CartItem.css';
import { useContext } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ShopContext } from '../../Context/ShopContext';
import remove_icon from '../../assets/cart_cross_icon.png';

const CartItem = () => {
  const { getProducts, cartItems, cartError, removeFromCart, checkout, user, getTotalCartAmount, getTotalCartItems } = useContext(ShopContext);
  const navigate = useNavigate();
  const [message, setMessage] = useState(null); // { text, success }
  const ordering = useRef(false); // stops a double click from ordering twice

  const showError = (error) => setMessage({ text: error.message });

  const remove = (id, size) => {
    setMessage(null);
    removeFromCart(id, size).catch(showError);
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
      setMessage({ text: `Thank you! Order #${order.id} is placed. Total: $${order.total}`, success: true });
    } catch (error) {
      showError(error);
    } finally {
      ordering.current = false;
    }
  };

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
              <p>${e.new_price}</p>
              <button className='cartitem-quantity'>{quantity}</button>
              <p>${quantity * e.new_price}</p>
              <img
                className='cartitem-remove-icon'
                src={remove_icon}
                alt=""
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
              <p>${getTotalCartAmount()}</p>
            </div>
            <hr />
            <div className="cartitems-total-items">
              <p>Shipping Fee</p>
              <p>Free</p>
            </div>
            <hr />
            <div className="cartitems-total-items">
              <h3>Total</h3>
              <h3>${getTotalCartAmount()}</h3>
            </div>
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
          <div className="cartitems-promobox">
            <input type="text" placeholder='promo code'/>
            <button>Submit</button>
          </div>
        </div>
      </div>
    </div>
  );
};

export default CartItem;
