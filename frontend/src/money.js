// 85 -> "$85", 76.5 -> "$76.50"
export const money = (amount) => `$${Number.isInteger(amount) ? amount : amount.toFixed(2)}`;
