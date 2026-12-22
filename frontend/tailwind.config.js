/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        // MacroMeal green, matching the business-plan collateral
        brand: {
          50: '#E8F5E9', 100: '#C8E6C9', 300: '#A5D6A7',
          500: '#4CAF50', 600: '#2E7D32', 800: '#1B5E20',
        },
      },
    },
  },
  plugins: [],
}
