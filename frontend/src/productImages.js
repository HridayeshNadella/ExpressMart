const images = import.meta.glob('./assets/product_*.png', { eager: true, import: 'default' });

// The backend sends a file name such as "product_1.png"; the pictures themselves are in assets.
export const productImage = (fileName) => images[`./assets/${fileName}`];
