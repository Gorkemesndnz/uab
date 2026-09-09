import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  test: {
    // Testler tarayici API'lerine dokunuyor (DOM, localStorage), o yuzden
    // node degil jsdom ortami.
    environment: 'jsdom',
    // describe/it/expect'i her dosyada import etmeye gerek kalmasin.
    globals: true,
    // Her test dosyasindan once calisir: jest-dom eslestiricileri ve
    // testler arasi temizlik burada kuruluyor.
    setupFiles: './src/test/setup.js',
    // Kaynak dosyalar disinda olcum yapmanin anlami yok.
    coverage: {
      include: ['src/**/*.{js,jsx}'],
      exclude: ['src/test/**', 'src/main.jsx', 'src/assets/**'],
    },
  },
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
