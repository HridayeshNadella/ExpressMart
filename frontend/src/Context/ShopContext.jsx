import { createContext, useCallback, useEffect, useRef, useState } from "react";
import { api, ApiError, ASSISTANT_URL } from "../api";
import { productImage } from "../productImages";

export const ShopContext = createContext(null);

const MAX_QUANTITY = 99;

const read = (key) => {
    try {
        return JSON.parse(localStorage.getItem(key));
    } catch {
        return null;
    }
};
const save = (key, value) => localStorage.setItem(key, JSON.stringify(value));

// A cart is a list of { productId, size, quantity }. Before login it lives in the browser.
const readGuestCart = () => {
    const cart = read("guest_cart");
    return Array.isArray(cart) ? cart : [];
};
const findItem = (cart, productId, size) => cart.find((item) => item.productId === productId && item.size === size);

const ShopContextProvider = (props) => {
    const [all_product, setProducts] = useState([]);
    const [productsStatus, setProductsStatus] = useState("loading"); // loading, ready or failed
    const [session, setSession] = useState(() => read("session")); // { token, user } or null
    const [cartItems, setCartItems] = useState(() => (read("session") ? [] : readGuestCart()));
    const [cartError, setCartError] = useState("");
    const [ordersVersion, setOrdersVersion] = useState(0); // goes up when the assistant changes an order
    const token = session?.token;
    const currentToken = useRef(token);
    const cartQueue = useRef(Promise.resolve());
    const latestCart = useRef([]); // the account's cart, as last sent by the backend

    useEffect(() => {
        api("/api/products")
            .then((products) => {
                setProducts(products.map((p) => ({ ...p, image: productImage(p.image) })));
                setProductsStatus("ready");
            })
            .catch(() => setProductsStatus("failed"));
    }, []);

    const changeSession = useCallback((next) => {
        currentToken.current = next?.token;
        if (next) save("session", next);
        else localStorage.removeItem("session");
        setSession(next);
        setCartItems(next ? [] : readGuestCart());
        setCartError("");
    }, []);

    // For requests that need a login. If the login has expired, the shopper is logged out.
    const request = useCallback(async (path, options) => {
        if (currentToken.current !== token) throw new ApiError("Please log in again", 401);
        try {
            return await api(path, { ...options, token });
        } catch (error) {
            if (error.status === 401 && currentToken.current === token) changeSession(null);
            throw error;
        }
    }, [token, changeSession]);

    // Cart requests run one at a time, so quick clicks can't show an older cart over a newer one.
    // "body" is a function, so it is worked out when the request's turn comes.
    const cartRequest = useCallback((path, options, readCart) => {
        const result = cartQueue.current.then(async () => {
            const response = await request(path, { ...options, body: options.body?.() });
            if (currentToken.current === token) {
                latestCart.current = readCart(response);
                setCartItems(latestCart.current);
                setCartError("");
            }
            return response;
        });
        cartQueue.current = result.catch(() => {});
        return result;
    }, [token, request]);

    const changeCart = useCallback((path, options) => cartRequest(path, options, (cart) =>
        cart.items.map(({ product, size, quantity }) => ({ productId: product.id, size, quantity }))), [cartRequest]);

    useEffect(() => {
        if (token) changeCart("/api/cart", {}).catch((error) => setCartError(error.message));
    }, [token, changeCart]);

    // Signing up or logging in also moves the browser's cart into the account.
    const startSession = async (path, details) => {
        const next = await api(path, { method: "POST", body: details });
        let guestCart = readGuestCart();
        for (const item of guestCart) {
            try {
                await api("/api/cart/items", {
                    method: "POST", token: next.token,
                    body: { product_id: item.productId, size: item.size, quantity: item.quantity },
                });
            } catch (error) {
                if (error.status === 0) break; // no connection: keep the rest for next time
            }
            guestCart = guestCart.filter((other) => other !== item);
            save("guest_cart", guestCart);
        }
        changeSession(next);
    };
    const signup = (details) => startSession("/api/auth/signup", details);
    const login = (details) => startSession("/api/auth/login", details);
    const logout = () => changeSession(null);

    const changeGuestQuantity = (productId, size, change) => {
        let cart = readGuestCart();
        const item = findItem(cart, productId, size);
        const quantity = (item?.quantity || 0) + change;
        if (quantity > MAX_QUANTITY) {
            throw new ApiError(`You can have at most ${MAX_QUANTITY} of one product in the same size`, 400);
        }
        if (item) item.quantity = quantity;
        else cart.push({ productId, size, quantity });
        cart = cart.filter((other) => other.quantity > 0);
        save("guest_cart", cart);
        setCartItems(cart);
    };
    const addToCart = async (productId, size) => {
        if (token) {
            await changeCart("/api/cart/items", {
                method: "POST", body: () => ({ product_id: productId, size, quantity: 1 }),
            });
        } else changeGuestQuantity(productId, size, 1);
    };
    // Takes one away, like the remove icon always did.
    const removeFromCart = async (productId, size) => {
        if (token) {
            await changeCart(`/api/cart/items/${productId}/${size}`, {
                method: "PUT",
                body: () => ({ quantity: Math.max(0, (findItem(latestCart.current, productId, size)?.quantity || 0) - 1) }),
            });
        } else changeGuestQuantity(productId, size, -1);
    };
    const checkout = () => cartRequest("/api/orders", { method: "POST" }, () => []);
    const getOrders = useCallback(() => request("/api/orders"), [request]);
    const askAssistant = async (path, body) => {
        const answer = await request(path, { method: "POST", body, url: ASSISTANT_URL });
        if (answer.cancelled.length > 0) setOrdersVersion((version) => version + 1);
        return answer;
    };
    const cancelOrder = (id) => request(`/api/orders/${id}/cancel`, { method: "POST" });

    const getProducts = (ids) => ids.map((id) => all_product.find((product) => product.id === id)).filter(Boolean);
    const getTotalCartAmount = () => {
        const total = cartItems.reduce((sum, { productId, quantity }) =>
            sum + (getProducts([productId])[0]?.new_price || 0) * quantity, 0);
        return Math.round(total * 100) / 100;
    };
    const getTotalCartItems = () => cartItems.reduce((sum, { quantity }) => sum + quantity, 0);

    const contextValue = {
        all_product, productsStatus, getProducts,
        user: session?.user, signup, login, logout,
        cartItems, cartError, addToCart, removeFromCart, checkout, getTotalCartAmount, getTotalCartItems,
        getOrders, cancelOrder, ordersVersion, askAssistant,
    };
    return (
        <ShopContext.Provider value={contextValue}>
            {props.children}
        </ShopContext.Provider>
    )
}
export default ShopContextProvider;
