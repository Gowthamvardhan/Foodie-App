/** @type {import('tailwindcss').Config} */
export default {
  content: ['./seller/index.html', './seller/src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        brand: {
          50: '#fdf0f1',
          100: '#fbe1e3',
          200: '#f7c3c8',
          500: '#e0394a',
          600: '#dc3545',
          700: '#b92a38',
        },
        ink: '#1c1c1c',
        surface: '#f7f8fa',
      },
      boxShadow: {
        card: '0 1px 2px rgba(16,24,40,.04), 0 6px 18px rgba(16,24,40,.07)',
      },
      fontFamily: {
        sans: ['Gilroy', 'Proxima Nova', 'Plus Jakarta Sans', 'Outfit', 'ui-sans-serif', 'system-ui', 'sans-serif'],
      },
    },
  },
  plugins: [],
};
