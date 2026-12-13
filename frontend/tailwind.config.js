/** @type {import('tailwindcss').Config} */
export default {
  content: [
    './index.html',
    './src/**/*.{js,jsx}',
  ],
  theme: {
    extend: {
      colors: {
        aicte: {
          navy: '#0F294A',
          blue: '#1D4ED8',
          saffron: '#EA580C',
          emerald: '#059669',
          slate: '#F8FAFC',
        },
      },
    },
  },
  plugins: [],
};
