import { useContext, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import './CSS/MyOrders.css';
import { ShopContext } from '../Context/ShopContext';
import Price from '../components/Price/Price';
import { money } from '../money';
import { productImage } from '../productImages';

const statusNames = { PLACED: 'Placed', SHIPPED: 'Shipped', DELIVERED: 'Delivered', CANCELLED: 'Cancelled' };

const MyOrders = () => {
  const { user, balance, getOrders, cancelOrder, ordersVersion } = useContext(ShopContext);
  const [orders, setOrders] = useState(null); // null while loading
  const [error, setError] = useState('');
  const [asking, setAsking] = useState(null); // id of the order we're asking "are you sure?" about
  const [cancelling, setCancelling] = useState(false);

  useEffect(() => {
    if (!user) return;
    getOrders().then(setOrders).catch((e) => setError(e.message));
  }, [user, getOrders, ordersVersion]);

  const cancel = async (id) => {
    setError('');
    setCancelling(true);
    try {
      const cancelled = await cancelOrder(id);
      setOrders((all) => all.map((order) => (order.id === id ? cancelled : order)));
    } catch (e) {
      setError(e.message);
      // The order may have shipped in the meantime, so show where it is now.
      if (e.status === 409) getOrders().then(setOrders).catch(() => {});
    } finally {
      setCancelling(false);
      setAsking(null);
    }
  };

  if (!user) {
    return <Navigate to='/login' state={{ from: '/orders' }} replace/>;
  }
  return (
    <div className='myorders'>
      <div className='myorders-heading'>
        <h1>My Orders</h1>
        {balance !== null && <p>Your demo money: <b>{money(balance)}</b></p>}
      </div>
      {error && <p className='shop-message' role='alert'>{error}</p>}
      {!orders && !error && <p>Loading your orders...</p>}
      {orders?.length === 0 && <p>You have no orders yet. <Link to='/'>Start shopping</Link></p>}
      {orders?.map((order) => (
        <section className='myorders-order' key={order.id} aria-label={`Order ${order.id}`}>
          <div className='myorders-top'>
            <h2>Order #{order.id}</h2>
            <span className={`myorders-status ${order.status.toLowerCase()}`}>{statusNames[order.status]}</span>
            {order.refunded > 0 && <span className='myorders-status refunded'>Refunded {money(order.refunded)}</span>}
            <span className='myorders-date'>{new Date(order.created_at).toLocaleDateString(undefined, { dateStyle: 'medium' })}</span>
          </div>
          {order.items.map((item) => (
            <div className='myorders-item' key={`${item.product_id} ${item.size}`}>
              <Link to={`/product/${item.product_id}`}><img src={productImage(item.image)} alt=''/></Link>
              <div>
                <p>{item.product_name}</p>
                <p className='myorders-details'>{item.size && `Size: ${item.size} · `}Quantity: {item.quantity}</p>
              </div>
              <p className='myorders-price'>{money(item.line_total)}</p>
            </div>
          ))}
          <div className='myorders-bottom'>
            <p>
              Total: <b><Price full={order.total + (order.discount || 0)} now={order.total}/></b>
              {order.promo_code && <span className='myorders-status promo'>{order.promo_code}</span>}
            </p>
            {order.status === 'PLACED' && (asking === order.id
              ? <div className='myorders-confirm'>
                  <span>Cancel this order?{order.paid > 0 && ` You'll get ${money(order.paid)} back.`}</span>
                  <button className='danger' onClick={() => cancel(order.id)} disabled={cancelling}>Yes, cancel it</button>
                  <button onClick={() => setAsking(null)} disabled={cancelling}>Keep it</button>
                </div>
              : <button onClick={() => setAsking(order.id)}>Cancel order</button>)}
          </div>
        </section>
      ))}
    </div>
  )
}

export default MyOrders
