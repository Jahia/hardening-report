import '@testing-library/jest-dom/vitest';
import {afterEach, beforeEach, expect} from 'vitest';
import {cleanup} from '@testing-library/react';

// The tests import the functions of Vitest, so Testing Library does not find a global afterEach.
afterEach(cleanup);

// An error in an event handler of a component does not fail the test that raised it: React gives
// the error to the window and goes on. So each test fails when the window received one.
let uncaught;
const collect = event => {
    uncaught.push(String(event.error ?? event.message));
};

beforeEach(() => {
    uncaught = [];
    window.addEventListener('error', collect);
});
afterEach(() => {
    window.removeEventListener('error', collect);
    expect(uncaught).toEqual([]);
});
