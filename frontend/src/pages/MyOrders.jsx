import { useContext, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import './CSS/MyOrders.css';
import { ShopContext } from '../Context/ShopContext';
import { money } from '../money';
import { productImage } from '../productImages';

const statusNames = { PLACED: 'Placed', SHIPPED: 'Shipped', DELIVERED: 'Delivered', CANCELLED: 'Cancelled' };
const REFRESH_MS = 10000;

const saveFile = (blob, name) => {
  const link = document.createElement('a');
  link.href = URL.createObjectURL(blob);
  link.download = name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 1000);
};

// What was paid for this item, so the items add up to the total. A discount is a whole percentage, taken off
// the price of each product and rounded to the cent, like the backend does it.
const paidFor = (item, { total, discount }) => {
  const percent = discount > 0 ? Math.round(100 * discount / (total + discount)) : 0;
  return item.quantity * Math.round(Math.round(item.unit_price * 100) * (100 - percent) / 100) / 100;
};

const MyOrders = () => {
  const { user, getOrders, getInvoice, cancelOrder, ordersVersion } = useContext(ShopContext);
  const [orders, setOrders] = useState(null); // null while loading
  const [error, setError] = useState('');
  const [asking, setAsking] = useState(null); // id of the order we're asking "are you sure?" about
  const [cancelling, setCancelling] = useState(false);
  const [downloading, setDownloading] = useState(null); // id of the order whose invoice is on its way

  useEffect(() => {
    if (!user) return;
    getOrders().then(setOrders).catch((e) => setError(e.message));
  }, [user, getOrders, ordersVersion]);

  // Orders ship and arrive by themselves, so keep looking while there is one that can still move.
  const moving = orders?.some((order) => order.status === 'PLACED' || order.status === 'SHIPPED');
  useEffect(() => {
    if (!user || !moving || cancelling) return;
    let stopped = false;
    const timer = setInterval(() => {
      getOrders().then((latest) => { if (!stopped) setOrders(latest); }).catch(() => {});
    }, REFRESH_MS);
    return () => {
      stopped = true;
      clearInterval(timer);
    };
  }, [user, moving, cancelling, getOrders]);

  const downloadInvoice = async (id) => {
    setError('');
    setDownloading(id);
    try {
      saveFile(await getInvoice(id), `expressmart-invoice-${id}.pdf`);
    } catch (e) {
      setError(e.message);
    } finally {
      setDownloading(null);
    }
  };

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

  const invoiceButton = (id) => (
    <button onClick={() => downloadInvoice(id)} disabled={downloading === id}>Invoice</button>
  );

  if (!user) {
    return <Navigate to='/login' state={{ from: '/orders' }} replace/>;
  }
  return (
    <div className='myorders'>
      <h1>My Orders</h1>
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
              <p className='myorders-price'>{money(paidFor(item, order))}</p>
            </div>
          ))}
          <div className='myorders-bottom'>
            <p>Total: <b>{money(order.total)}</b></p>
            {order.status === 'PLACED' && (asking === order.id
              ? <div className='myorders-confirm'>
                  <span>Cancel this order?{order.paid > 0 && ` You'll get ${money(order.paid)} back.`}</span>
                  <button className='danger' onClick={() => cancel(order.id)} disabled={cancelling}>Yes, cancel it</button>
                  <button onClick={() => setAsking(null)} disabled={cancelling}>Keep it</button>
                </div>
              : <div className='myorders-confirm'>
                  {invoiceButton(order.id)}
                  <button onClick={() => setAsking(order.id)}>Cancel order</button>
                </div>)}
            {order.status !== 'PLACED' && invoiceButton(order.id)}
          </div>
        </section>
      ))}
    </div>
  )
}

export default MyOrders
