import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    // Backend'de henüz CORS yapılandırması yok. Dev sunucusu /api isteklerini
    // 8080'e kendisi iletirse tarayıcı açısından her şey aynı origin'den gelmiş
    // olur ve CORS devreye girmez. Backend'e CORS eklenince bu proxy kalabilir
    // de, kaldırılıp VITE_API_BASE_URL ile doğrudan da konuşulabilir.
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
