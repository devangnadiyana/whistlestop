import { act, renderHook } from '@testing-library/react';
import { AppProvider, useApp } from './AppContext';

const wrapper = ({ children }) => <AppProvider>{children}</AppProvider>;

function renderApp() {
  return renderHook(() => useApp(), { wrapper }).result;
}

function latte(size, quantity = 1) {
  return { menuItemId: 1, name: 'Latte', size, quantity, price: 3.5 };
}

beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
});

test('adding the same drink in the same size again increases its quantity', () => {
  const app = renderApp();

  act(() => app.current.addToBasket(latte('REGULAR')));
  act(() => app.current.addToBasket(latte('REGULAR', 2)));

  expect(app.current.basket).toHaveLength(1);
  expect(app.current.basket[0].quantity).toBe(3);
  expect(app.current.basketCount).toBe(3);
});

test('the same drink in another size is a separate basket line', () => {
  const app = renderApp();

  act(() => app.current.addToBasket(latte('REGULAR')));
  act(() => app.current.addToBasket(latte('LARGE')));

  expect(app.current.basket.map(item => item.size)).toEqual(['REGULAR', 'LARGE']);
  expect(app.current.basketCount).toBe(2);
});

test('decreasing a line to zero removes it from the basket', () => {
  const app = renderApp();
  act(() => app.current.addToBasket(latte('REGULAR', 2)));

  act(() => app.current.decreaseBasketItem(1, 'REGULAR'));
  expect(app.current.basket[0].quantity).toBe(1);

  act(() => app.current.decreaseBasketItem(1, 'REGULAR'));
  expect(app.current.basket).toHaveLength(0);
});

test('increasing and removing only touch the matching size', () => {
  const app = renderApp();
  act(() => app.current.addToBasket(latte('REGULAR')));
  act(() => app.current.addToBasket(latte('LARGE')));

  act(() => app.current.increaseBasketItem(1, 'LARGE'));
  act(() => app.current.removeBasketItem(1, 'REGULAR'));

  expect(app.current.basket).toEqual([latte('LARGE', 2)]);
});

test('clearing the basket empties it', () => {
  const app = renderApp();
  act(() => app.current.addToBasket(latte('REGULAR', 3)));

  act(() => app.current.clearBasket());

  expect(app.current.basket).toEqual([]);
  expect(app.current.basketCount).toBe(0);
});

test('the current order id is kept after a page reload', () => {
  const app = renderApp();

  act(() => app.current.setCurrentOrderId('42'));
  expect(localStorage.getItem('currentOrderId')).toBe('42');
  expect(renderApp().current.currentOrderId).toBe('42');

  act(() => app.current.setCurrentOrderId(null));
  expect(localStorage.getItem('currentOrderId')).toBeNull();
});
