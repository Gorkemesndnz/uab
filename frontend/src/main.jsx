import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createTheme, MantineProvider } from '@mantine/core'
import '@mantine/core/styles.css'
import './index.css'
import App from './App'

// Bakanlık kırmızısı Mantine'in renk ölçeğine tanıtıldı (10 ton zorunlu).
const theme = createTheme({
  fontFamily: "'Inter', ui-sans-serif, system-ui, 'Segoe UI', sans-serif",
  primaryColor: 'uabRed',
  defaultRadius: 'md',
  colors: {
    uabRed: [
      '#fff0f0', '#ffe0e1', '#ffc2c4', '#ff9ea2', '#f96e74',
      '#e94249', '#d81e26', '#b3151d', '#8f1017', '#6b0b11',
    ],
  },
})

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <MantineProvider theme={theme}>
      <App />
    </MantineProvider>
  </StrictMode>,
)
