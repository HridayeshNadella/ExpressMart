import React, { useContext } from 'react'
import './NewCollections.css';
import new_collections from '../../assets/new_collections';
import Item from '../Item/Item';
import { ShopContext } from '../../Context/ShopContext';
const NewCollections = () => {
  const { getProducts } = useContext(ShopContext);
  return (
    <div className='new-collections'>
      <h1>NEW COLLECTIONS</h1>
      <hr></hr>
      <div className="collections">
         {getProducts(new_collections).map((item,i)=>{
          return <Item key={i} id={item.id} name={item.name} image={item.image} new_price={item.new_price} old_price={item.old_price}/>
         })}
      </div>
    </div>
  )
}

export default NewCollections;
