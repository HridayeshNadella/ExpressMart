
import './App.css'
import { useContext, useEffect } from 'react';

import Navbar from './components/Navbar/Navbar'
import {BrowserRouter,Route,Routes,useLocation} from 'react-router-dom';
import { ShopContext } from './Context/ShopContext';
import Shop from './pages/Shop';
import ShopCategory from './pages/ShopCategory';
import Product from './pages/Product';
import LoginSignup from './pages/LoginSignup';
import Cart from './pages/Cart';
import MyOrders from './pages/MyOrders';
import Footer from './components/Footer/Footer';
import ChatBox from './components/ChatBox/ChatBox';
import men_banner from  './assets/banner_mens.png';
import women_banner from './assets/banner_women.png';
import kids_banner from './assets/banner_kids.png';

const ScrollToTop = () => {
  const { pathname } = useLocation();
  useEffect(() => { window.scrollTo(0, 0); }, [pathname]);
  return null;
};

function App() {
  const { productsStatus, user } = useContext(ShopContext);
 

  return (
    <>
    <BrowserRouter>
    <ScrollToTop/>
    <Navbar></Navbar>
    {productsStatus === 'failed' && <p className='shop-message' role='alert'>Our products can&apos;t be loaded right now. Please try again in a moment.</p>}
    <Routes>
      <Route path='/' element={<Shop/>}/>
      <Route path='/men' element={<ShopCategory  banner={men_banner} category="men" />}/>
      <Route path='/women' element={<ShopCategory banner={women_banner}  category="women" />}/>
      <Route path='/kids' element={<ShopCategory  banner={kids_banner} category="kid"/>}/>
      <Route path='/product' element={<Product/>}>
      <Route path=':productId' element={<Product/>}></Route>
      </Route>
      <Route path='cart' element={<Cart/>}></Route>
      <Route path='orders' element={<MyOrders/>}/>
      <Route path='login' element={<LoginSignup/>}/>
    </Routes>
    <Footer></Footer>
    <ChatBox key={user?.id} />
    </BrowserRouter>
     
    </>
  )
}

export default App
