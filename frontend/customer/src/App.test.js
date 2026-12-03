import { render, screen } from '@testing-library/react';
import App from './App';
import { AppProvider } from './context/AppContext';

test('opens on the sign-in page', () => {
  render(
    <AppProvider>
      <App />
    </AppProvider>
  );

  expect(screen.getByRole('heading', { name: /welcome/i })).toBeInTheDocument();
});
