import React from 'react'
import { CATEGORY_NAMES } from '../../categoryNames';
import './Breadcrum.css';
import arrow_icon from '../../assets/breadcrum_arrow.png';
const Breadcrum = (props) => {
  const {product}=props;
  return (
    <div className='breadcrum'>
       HOME <img src={arrow_icon} alt=""></img> SHOP <img src={arrow_icon} alt=""></img> {CATEGORY_NAMES[product.category]} <img src={arrow_icon} alt=""></img> {product.name}
    </div>
  )
}
export default Breadcrum;
