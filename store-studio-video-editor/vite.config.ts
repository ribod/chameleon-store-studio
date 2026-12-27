import preact from '@preact/preset-vite'
import { defineConfig } from 'vite'

// Gradle puts build/web inside the program as /web, next to the canvas in /web/player
export default defineConfig({
  plugins: [preact()],
  build: { outDir: 'build/web', emptyOutDir: true },
})
