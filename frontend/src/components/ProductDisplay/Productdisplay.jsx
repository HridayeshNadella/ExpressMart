import React, { useContext, useState } from 'react'
import './Productdisplay.css';
import star_icon from '../../assets/star_icon.png';
import star_dull_icon from '../../assets/star_dull_icon.png';
import { ShopContext } from '../../Context/ShopContext';
const sizes = ['S', 'M', 'L', 'XL', 'XXL'];
const Productdisplay = (props) => {
    const {product} =props;
    const {addToCart} = useContext(ShopContext);
    const [error, setError] = useState('');
    const [size, setSize] = useState('');
    const chooseSize = (newSize) => {
      setSize(newSize);
      setError('');
    };
    const add = () => {
      if (!size) {
        setError('Please choose a size');
        return;
      }
      setError('');
      addToCart(product.id, size).catch((e) => setError(e.message));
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
           <button onClick={add}>Add to Cart</button>
           {error && <p className='shop-message' role='alert'>{error}</p>}

           <p className='productdisplay-right-category'><span>Category :</span>Women,T-shirt,Crop Top</p>
           <p className='productdisplay-right-category'><span>Tags :</span>Modern,Latest</p>


      </div>
    </div>
  )
}

export default Productdisplay
