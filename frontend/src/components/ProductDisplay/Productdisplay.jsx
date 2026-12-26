import React, { useContext, useRef, useState } from 'react'
import { Link } from 'react-router-dom';
import './Productdisplay.css';
import star_icon from '../../assets/star_icon.png';
import star_dull_icon from '../../assets/star_dull_icon.png';
import { ShopContext } from '../../Context/ShopContext';
const sizes = ['S', 'M', 'L', 'XL', 'XXL'];
// The button waits at least this long, so a quick double click adds only one.
const MIN_WAIT_MS = 700;
const Productdisplay = (props) => {
    const {product} =props;
    const {addToCart} = useContext(ShopContext);
    const [error, setError] = useState('');
    const [size, setSize] = useState('');
    const [adding, setAdding] = useState(false);
    const [added, setAdded] = useState(false);
    const busy = useRef(false); // stops a second click before the button is redrawn as disabled
    const chooseSize = (newSize) => {
      setSize(newSize);
      setError('');
      setAdded(false);
    };
    const add = async () => {
      if (busy.current) return;
      if (!size) {
        setError('Please choose a size');
        return;
      }
      busy.current = true;
      setAdding(true);
      setError('');
      setAdded(false);
      const minWait = new Promise((resolve) => setTimeout(resolve, MIN_WAIT_MS));
      try {
        await addToCart(product.id, size);
        await minWait;
        setAdded(true);
      } catch (e) {
        setError(e.message);
      } finally {
        busy.current = false;
        setAdding(false);
      }
    };
  return (
    <div className='productdisplay'>
      <div className="productdisplay-left">
           <div className="productdisplay-img-list">
            <img src={product.image} alt="" />
            <img src={product.image} alt="" />
            <img src={product.image} alt="" />
            <img src={product.image} alt="" />
           </div>
      </div>
      <div className="productdisplay-img">
        <img  className="productdisplay-main-img" src={product.image} alt="" />
      </div>
      <div className="productdisplay-right">
           <h1>{product.name}</h1>
           <div className="productdisplay-right-stars">
               <img src={star_icon} alt="" />
               <img src={star_icon} alt="" />
               <img src={star_icon} alt="" />
               <img src={star_icon} alt="" />
               <img src={star_dull_icon} alt="" />
               <p>122</p>
           </div>
           <div className="productdisplay-right-prices">
             <div className="productdisplay-right-price-old">${product.old_price}</div>
             <div className="productdisplay-right-price-new">${product.new_price}</div>
           </div>
           <div className="productdisplay-right-description">
            A  soft, woolen sweatshirt, perfect for chilly days. Crafted from high-quality, breathable wool, it offers natural insulation while remaining lightweight. The classic, relaxed fit and ribbed cuffs ensure all-day comfort and style, whether you're lounging at home or heading out.
           </div>
           <div className="productdisplay-right-size">
            <h1>Select Size</h1>
            <div className="productdisplay-right-size-select">
              {sizes.map((s) => (
                <button key={s} className={s === size ? 'selected' : ''} aria-pressed={s === size} onClick={() => chooseSize(s)}>{s}</button>
              ))}
            </div>
           </div>
           <button className='productdisplay-add' onClick={add} disabled={adding}>
            {adding && <span className='productdisplay-spinner' aria-hidden='true'></span>}
            {adding ? 'Adding...' : 'Add to Cart'}
           </button>
           {added && <p className='shop-message success' role='status'>Added to your cart. <Link to='/cart'>View cart</Link></p>}
           {error && <p className='shop-message' role='alert'>{error}</p>}

           <p className='productdisplay-right-category'><span>Category :</span>Women,T-shirt,Crop Top</p>
           <p className='productdisplay-right-category'><span>Tags :</span>Modern,Latest</p>


      </div>
    </div>
  )
}

export default Productdisplay
