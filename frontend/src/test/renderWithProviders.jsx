import { render } from '@testing-library/react'
import { MantineProvider } from '@mantine/core'
import { MemoryRouter } from 'react-router-dom'
import { AuthContext } from '../auth/authContextObject'

/**
 * Testte kullanilan varsayilan oturum. Gercek AuthProvider'i kullanmiyoruz:
 * o localStorage okuyup token cozuyor, yani testin konusu olmayan bir suru
 * on kosul getiriyor. Burada sadece bilesenlerin ihtiyaci olan sekli veriyoruz.
 */
const DEFAULT_SESSION = {
  tcNo: '12345678901',
  role: 'ROLE_CANDIDATE',
  isAdmin: false,
}

/**
 * Bilesenleri uygulamadaki saglayicilarla birlikte render eder.
 *
 * Neden gerekli: Mantine bilesenleri MantineProvider olmadan, yonlendirme
 * kullananlar Router olmadan, AppHeader gibi bilesenler de AuthContext
 * olmadan render sirasinda patlar. Her test dosyasinda ayni sarmalayiciyi
 * tekrar yazmak yerine tek yerde topluyoruz.
 *
 * Tema kasitli olarak sade: testler renk tonuna bakmiyor, main.jsx'teki
 * gercek temayi buraya kopyalarsak iki yerde bakim yapmak gerekirdi.
 *
 * @param ui           render edilecek bilesen
 * @param initialEntry testin basladigi adres
 * @param session      oturum bilgisi; null verilirse "giris yapilmamis" olur
 * @param authOverride login/logout gibi alanlari testte gozlemlemek icin
 */
export function renderWithProviders(
  ui,
  { initialEntry = '/', session = DEFAULT_SESSION, authOverride = {} } = {},
) {
  const auth = {
    session,
    isAuthenticated: session !== null,
    login: async () => session,
    logout: () => {},
    ...authOverride,
  }

  return render(ui, {
    wrapper: ({ children }) => (
      <MantineProvider>
        <AuthContext.Provider value={auth}>
          <MemoryRouter initialEntries={[initialEntry]}>{children}</MemoryRouter>
        </AuthContext.Provider>
      </MantineProvider>
    ),
  })
}

/**
 * Testing Library'nin siklikla kullanilan araclarini buradan geciriyoruz ki
 * test dosyalari tek yerden import etsin. `export *` yerine acik liste:
 * lint kurali (react/only-export-components) yildizli ihracatin icinde ne
 * oldugunu dogrulayamadigi icin uyariyor.
 */
export { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
export { default as userEvent } from '@testing-library/user-event'
