import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, vi } from 'vitest'

/**
 * Her test dosyasindan once calisir (bkz. vite.config.js -> test.setupFiles).
 *
 * Buradaki her sey bir testin baska bir testi etkilemesini onlemek icin var:
 * DOM'da kalan bilesenler, onceki testten kalmis token, sahte fonksiyonlarin
 * cagri gecmisi. Sirali calistiginda gecip tek basina calistiginda kalan
 * (veya tersi) testler genelde bu temizligin eksikliginden cikar.
 */
afterEach(() => {
  cleanup()
  localStorage.clear()
  vi.clearAllMocks()
})

/**
 * jsdom bu ikisini uygulamiyor ama Mantine bunlara bakiyor; olmazsa
 * bilesenler render sirasinda patlar.
 */
window.matchMedia =
  window.matchMedia ||
  ((query) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener: () => {},
    removeListener: () => {},
    addEventListener: () => {},
    removeEventListener: () => {},
    dispatchEvent: () => false,
  }))

class ResizeObserverStub {
  observe() {}
  unobserve() {}
  disconnect() {}
}
window.ResizeObserver = window.ResizeObserver || ResizeObserverStub

// jsdom'da yok; Mantine'in bazi bilesenleri (Modal, ScrollArea) cagiriyor.
window.scrollTo = window.scrollTo || (() => {})
