// jest-dom adds matchers such as toBeInTheDocument().
import '@testing-library/jest-dom';
import { TextDecoder, TextEncoder } from 'util';

// React Router 7 needs TextEncoder, which the test DOM (jsdom) does not provide.
Object.assign(global, { TextDecoder, TextEncoder });
