import { useContext, useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import './ChatBox.css';
import { money } from '../../money';
import { ShopContext } from '../../Context/ShopContext';

const welcome = { from: 'assistant', text: 'Hi! Ask me about your orders, such as "Where is my last order?" or "Cancel order 12".' };

const OrderToCancel = ({ order }) => (
  <div className='chatbox-order'>
    <p><b>Order #{order.orderId}</b> · {money(order.total)}</p>
    {order.items.map((item, i) => (
      <p key={i}>{item.quantity} × {item.productName}{item.size !== 'not recorded' && `, size ${item.size}`}</p>
    ))}
  </div>
);

const ChatBox = () => {
  const { user, askAssistant } = useContext(ShopContext);
  const { pathname } = useLocation();
  const [open, setOpen] = useState(false);
  const [conversationId] = useState(() => crypto.randomUUID());
  const [messages, setMessages] = useState([welcome]);
  const [confirm, setConfirm] = useState(null); // { id, orders } while we wait for Yes or No
  const [text, setText] = useState('');
  const [waiting, setWaiting] = useState(false);
  const input = useRef(null);
  const end = useRef(null);

  useEffect(() => { if (open) input.current?.focus(); }, [open]);
  useEffect(() => { if (open) end.current?.scrollIntoView({ block: 'nearest' }); }, [open, messages, confirm, waiting]);

  const say = (...added) => setMessages((all) => [...all, ...added]);

  const send = async (path, body, shown) => {
    const question = confirm;
    say({ from: 'customer', text: shown });
    setConfirm(null);
    setWaiting(true);
    try {
      const answer = await askAssistant(path, { conversation_id: conversationId, ...body });
      // This comes from the shop itself, so it is right even if the assistant words it badly.
      say(...answer.cancelled.map((id) => ({ from: 'shop', text: `Order #${id} is cancelled.` })));
      if (answer.refunded > 0) say({ from: 'shop', text: `${money(answer.refunded)} is back in your demo money.` });
      if (answer.reply) say({ from: 'assistant', text: answer.reply });
      setConfirm(answer.confirm);
    } catch (error) {
      say({ from: 'error', text: error.message });
      if (error.status !== 409) setConfirm(question);
      if (body.message) setText((typed) => typed || body.message);
    } finally {
      setWaiting(false);
      input.current?.focus();
    }
  };
  const decide = (approve) =>
    send('/chat/confirm', { confirm_id: confirm.id, approve }, approve ? 'Yes, cancel' : 'No, keep');

  const submit = (event) => {
    event.preventDefault();
    const message = text.trim();
    if (!message || waiting) return;
    setText('');
    if (confirm && /^(yes|no)[.!]?$/i.test(message)) decide(/^yes/i.test(message));
    else send('/chat', { message }, message);
  };

  const refund = confirm?.orders.reduce((sum, order) => sum + (order.paid || 0), 0);

  if (!open) {
    return <button className='chatbox-open' onClick={() => setOpen(true)}>Order help</button>;
  }
  return (
    <section className='chatbox' aria-label='Order help' onKeyDown={(e) => { if (e.key === 'Escape') setOpen(false); }}>
      <header>
        <h2>Order help</h2>
        <button onClick={() => setOpen(false)} aria-label='Close order help'>✕</button>
      </header>
      {!user
        ? <p className='chatbox-login'>
            Please <Link to='/login' state={{ from: pathname === '/login' ? '/' : pathname }}>log in</Link> to ask about your orders.
          </p>
        : <>
            <div className='chatbox-messages' role='log'>
              {messages.map((message, i) => <p key={i} className={`chatbox-message ${message.from}`}>{message.text}</p>)}
              {confirm && (
                <div className='chatbox-confirm'>
                  <p>
                    {confirm.orders.length === 1 ? 'Cancel this order?' : 'Cancel these orders?'}
                    {refund > 0 && ` You'll get ${money(refund)} back.`} This can&apos;t be undone.
                  </p>
                  {confirm.orders.map((order) => <OrderToCancel key={order.orderId} order={order}/>)}
                  <button className='danger' onClick={() => decide(true)}>Yes, cancel</button>
                  <button onClick={() => decide(false)}>No, keep</button>
                </div>
              )}
              {waiting && <p className='chatbox-message assistant waiting'>Checking... this can take a minute.</p>}
              <div ref={end}/>
            </div>
            <form onSubmit={submit}>
              <input ref={input} value={text} onChange={(e) => setText(e.target.value)} maxLength={1000}
                placeholder='Ask about your orders' aria-label='Your message'/>
              <button disabled={waiting || !text.trim()}>Send</button>
            </form>
            <p className='chatbox-note'>Answers come from an AI and can be wrong. My Orders is always right.</p>
          </>}
    </section>
  );
};

export default ChatBox
