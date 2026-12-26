import React, { useContext } from 'react'
import {ShopContext} from '../Context/ShopContext';
import {useParams} from 'react-router-dom'
import  Breadcrum  from '../components/Breadcrums/Breadcrum';
import Productdisplay from '../components/ProductDisplay/Productdisplay';
import DescriptionBox from '../components/DescriptionBox/DescriptionBox';
import RelatedProducts from '../components/RelatedProducts/RelatedProducts';
const Product = () => {
  const {all_product, productsStatus} = useContext(ShopContext);
  const {productId} = useParams();
  const product =all_product.find((e)=>e.id === Number(productId))
  if (productsStatus !== 'ready') {
    return null;
  }
  if (!product) {
    return <div>Product not found</div>;
  }
  return (
    <div>
      <Breadcrum product={product}/>
      <Productdisplay key={product.id} product={product}/>
      <DescriptionBox/>
      <RelatedProducts/>
    </div>
  )
}

export default Product
