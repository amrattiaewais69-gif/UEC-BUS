/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        // UEC brand purple #4E4099 as primary; navy #0a1f3c for dark surfaces
        primary: {
          50: '#f2effa',
          100: '#e4ddf4',
          200: '#c9bce8',
          300: '#a892d6',
          400: '#8669c0',
          500: '#654dab',
          600: '#4e4099',
          700: '#3f347f',
          800: '#332a68',
          900: '#251f4e',
          950: '#161238',
        },
        navy: {
          DEFAULT: '#0a1f3c',
          dark: '#071426',
        },
        gold: {
          100: '#f3e9d2',
          200: '#e7d3a6',
          300: '#d9bc82',
          400: '#cfa964',
          500: '#c5a358',
          600: '#a8873f',
          700: '#876c32',
        },
      },
      fontFamily: {
        sans: ['Lato', 'Inter', 'Segoe UI', 'Tahoma', 'Arial', 'sans-serif'],
      },
    },
  },
  plugins: [],
};
