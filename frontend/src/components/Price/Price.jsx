import './Price.css';
import { money } from '../../money';

// Shows the price. If a discount made it lower than "full", the full price is crossed out before it.
const Price = ({ full, now }) => (now < full
  ? <><s className='price-full'>{money(full)}</s> <span className='price-discounted'>{money(now)}</span></>
  : money(now));

export default Price;
