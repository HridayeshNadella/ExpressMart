import { useEffect, useState } from 'react';

const secondsUntil = (time) => Math.max(0, Math.ceil((time - Date.now()) / 1000));

// Counts down to a moment, such as 29:59, 29:58, ...
const Countdown = ({ until }) => {
  const [seconds, setSeconds] = useState(() => secondsUntil(until));

  useEffect(() => {
    const update = () => setSeconds(secondsUntil(until));
    update();
    const timer = setInterval(update, 1000);
    return () => clearInterval(timer);
  }, [until]);

  return <span role='timer'>{Math.floor(seconds / 60)}:{String(seconds % 60).padStart(2, '0')}</span>;
};

export default Countdown;
