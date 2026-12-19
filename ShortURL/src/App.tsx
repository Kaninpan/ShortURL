import {
  createContext,
  useContext,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
  type FormEvent,
  type PropsWithChildren,
} from 'react'
import { createPortal } from 'react-dom'
import { ApiError } from './api-errors'
import { AuthProvider } from './auth'
import { useAuth } from './auth-context'
import { getLanguage, translate } from './i18n'
import { useLanguage } from './language-context'
import { LanguageProvider } from './language-provider'
import { CaptchaWidget, type CaptchaProof } from './CaptchaWidget'
import './App.neo.css'

interface UrlRecord {
  id: string
  originalUrl: string
  shortCode: string
  shortUrl: string
  expiresAt: string | null
  createdAt: string
}

interface Profile {
  id: string
  email: string
  role: string
  status: string
  createdAt: string
}

interface UrlStats {
  id: string
  shortCode: string
  totalClicks: number
  dailyClicks: DailyClick[]
}

interface DailyClick {
  date: string
  clicks: number
}

interface AnalyticsResponse {
  totalClicks: number
  dailyClicks: DailyClick[]
  urls: Array<{ id: string; shortCode: string; totalClicks: number }>
}

interface MessageResponse {
  message: string
  emailChanged?: boolean
}

type Navigate = (to: string) => void
const NavigationContext = createContext<Navigate>(() => undefined)
const pendingVerificationEmailKey = 'shorturl.pending-verification-email'
type Theme = 'light' | 'dark'
const ThemeContext = createContext<{ theme: Theme; toggleTheme: () => void } | null>(null)

function useNavigate() {
  return useContext(NavigationContext)
}

function useTheme() {
  const context = useContext(ThemeContext)
  if (!context) throw new Error('useTheme must be used inside ThemeProvider')
  return context
}

function ThemeProvider({ children }: PropsWithChildren) {
  const [theme, setTheme] = useState<Theme>(() =>
    typeof localStorage !== 'undefined' && localStorage.getItem('shorturl.theme') === 'dark'
      ? 'dark'
      : 'light',
  )

  useEffect(() => {
    localStorage.setItem('shorturl.theme', theme)
    document.documentElement.dataset.theme = theme
  }, [theme])

  const toggleTheme = () => setTheme((current) => current === 'light' ? 'dark' : 'light')
  return <ThemeContext.Provider value={{ theme, toggleTheme }}>{children}</ThemeContext.Provider>
}

function Link({
  to,
  children,
  className,
}: PropsWithChildren<{ to: string; className?: string }>) {
  const navigate = useNavigate()
  return (
    <a
      className={className}
      href={to}
      onClick={(event) => {
        if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return
        event.preventDefault()
        navigate(to)
      }}
    >
      {children}
    </a>
  )
}

function getErrorMessage(error: unknown) {
  if (error instanceof ApiError) {
    if (error.status === 401) return translate('ข้อมูลเข้าสู่ระบบไม่ถูกต้อง หรือเซสชันหมดอายุ')
    if (error.status === 403) return translate('บัญชีนี้ยังไม่พร้อมใช้งาน')
    if (error.status === 429) return translate('ดำเนินการถี่เกินไป กรุณารอสักครู่แล้วลองใหม่')
    const translated = translate(error.message)
    if (translated !== error.message) return translated
    if (error.status === 400) {
      return translate('กรุณาตรวจสอบข้อมูลที่กรอกให้ถูกต้อง', 'Please check the information you entered.')
    }
    return error.message
  }
  return error instanceof Error
    ? translate(error.message)
    : translate('เกิดข้อผิดพลาด กรุณาลองอีกครั้ง')
}

function AppShell() {
  const { authenticated } = useAuth()
  const { language } = useLanguage()
  const [route, setRoute] = useState(`${window.location.pathname}${window.location.search}`)
  const navigate = (to: string) => {
    window.history.pushState(null, '', to)
    setRoute(`${window.location.pathname}${window.location.search}`)
    window.scrollTo({
      top: 0,
      behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth',
    })
  }
  const url = useMemo(() => new URL(route, window.location.origin), [route])
  const path = url.pathname
  const protectedPage =
    path === '/dashboard' ||
    path === '/profile' ||
    path === '/change-password' ||
    path === '/analytics' ||
    path === '/urls/new' ||
    /^\/urls\/[^/]+$/.test(path)

  useEffect(() => {
    const handlePopState = () => setRoute(`${window.location.pathname}${window.location.search}`)
    window.addEventListener('popstate', handlePopState)
    return () => window.removeEventListener('popstate', handlePopState)
  }, [])

  useEffect(() => {
    if (protectedPage && !authenticated) {
      window.location.replace(`/login?returnTo=${encodeURIComponent(route)}`)
    }
  }, [authenticated, protectedPage, route])

  let page
  if (path === '/') page = <HomePage />
  else if (path === '/login') page = <LoginPage />
  else if (path === '/register') page = <RegisterPage />
  else if (path === '/verify-email') page = <VerifyEmailPage url={url} />
  else if (path === '/forgot-password') page = <ForgotPasswordPage />
  else if (path === '/reset-password') page = <ResetPasswordPage url={url} />
  else if (path === '/reactivate') page = <ReactivatePage />
  else if (path === '/dashboard') page = <DashboardPage />
  else if (path === '/profile') page = <ProfilePage />
  else if (path === '/change-password') page = <ChangePasswordPage />
  else if (path === '/analytics') page = <AnalyticsPage />
  else if (path === '/urls/new') page = <CreateUrlPage />
  else if (/^\/urls\/[^/]+$/.test(path)) page = <UrlDetailPage id={path.split('/').at(-1) ?? ''} />
  else page = <NotFoundPage />

  return (
    <NavigationContext.Provider value={navigate}>
      <div className="app-shell" lang={language}>
        <Header />
        <main className="main-content">{page}</main>
        <footer className="site-footer">
          <div className="footer-brand">
            <Link to="/" className="brand"><span className="brand-mark">⚡</span><span>ShortURL</span></Link>
            <p>{translate('ลิงก์สั้น จัดการง่าย ปลอดภัย')}</p>
          </div>
          <div className="footer-column">
            <strong>{translate('ผลิตภัณฑ์', 'PRODUCT')}</strong>
            <a href="/#features">{translate('คุณสมบัติ', 'Features')}</a>
            <a href="/#how-it-works">{translate('วิธีใช้งาน', 'How it works')}</a>
            <a href="/#faq">{translate('คำถามที่พบบ่อย', 'FAQ')}</a>
          </div>
          <div className="footer-column">
            <strong>{translate('บัญชี', 'ACCOUNT')}</strong>
            <Link to="/login">{translate('เข้าสู่ระบบ')}</Link>
            <Link to="/register">{translate('สมัครสมาชิก')}</Link>
            {authenticated && <Link to="/dashboard">{translate('ลิงก์ของฉัน')}</Link>}
          </div>
          <div className="footer-action">
            <strong>{translate('มีลิงก์พร้อมย่อไหม?', 'READY TO SHORTEN A LINK?')}</strong>
            <a className="button" href="/#shorten">{translate('เริ่มย่อลิงก์', 'Shorten a link')} <span aria-hidden="true">↗</span></a>
          </div>
        </footer>
      </div>
    </NavigationContext.Provider>
  )
}

function Header() {
  const { authenticated, logout } = useAuth()
  const { language, setLanguage } = useLanguage()
  const { theme, toggleTheme } = useTheme()
  const navigate = useNavigate()
  const [busy, setBusy] = useState(false)
  const [logoutError, setLogoutError] = useState('')

  async function handleLogout() {
    setBusy(true)
    try {
      await logout()
    } catch {
      setLogoutError(translate('ล้างเซสชันในเบราว์เซอร์แล้ว แต่แจ้งเซิร์ฟเวอร์ให้เพิกถอน Token ไม่สำเร็จ'))
    } finally {
      setBusy(false)
      navigate('/')
    }
  }

  return (
    <header className="site-header">
      <div className="header-inner">
        <Link to="/" className="brand">
          <span className="brand-mark">⚡</span>
          <span className="brand-wordmark">ShortURL</span>
        </Link>
        <nav className="main-nav" aria-label={translate('เมนูหลัก')}>
          {authenticated ? (
            <>
              <Link to="/dashboard">{translate('ลิงก์ของฉัน')}</Link>
              <Link to="/analytics">{translate('สถิติ')}</Link>
              <Link to="/profile">{translate('บัญชี')}</Link>
            </>
          ) : (
            <Link to="/login">{translate('เข้าสู่ระบบ')}</Link>
          )}
        </nav>
        <div className="header-actions">
          <button
            type="button"
            className="theme-toggle"
            aria-label={theme === 'light' ? translate('เปิดโหมดมืด', 'Switch to dark mode') : translate('เปิดโหมดสว่าง', 'Switch to light mode')}
            aria-pressed={theme === 'dark'}
            title={theme === 'light' ? translate('โหมดมืด', 'Dark mode') : translate('โหมดสว่าง', 'Light mode')}
            onClick={toggleTheme}
          >
            <span aria-hidden="true">{theme === 'light' ? '◐' : '☼'}</span>
          </button>
          <button
            type="button"
            className="language-toggle"
            aria-label={language === 'th' ? 'Switch language to English' : 'เปลี่ยนภาษาเป็นไทย'}
            onClick={() => setLanguage(language === 'th' ? 'en' : 'th')}
          >
            {language === 'th' ? 'EN' : 'ไทย'}
          </button>
          {authenticated ? (
            <button className="nav-logout" type="button" disabled={busy} onClick={() => void handleLogout()}>
              {busy ? translate('กำลังออก...') : translate('ออกจากระบบ')}
            </button>
          ) : (
            <Link to="/register" className="button button-small header-register">{translate('สมัครสมาชิก')}</Link>
          )}
        </div>
        {logoutError && <span className="logout-warning" role="alert">{logoutError}</span>}
      </div>
    </header>
  )
}

function HomePage() {
  const { authenticated, request } = useAuth()
  const [originalUrl, setOriginalUrl] = useState('')
  const [shortCode, setShortCode] = useState('')
  const [result, setResult] = useState<UrlRecord | null>(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [copied, setCopied] = useState(false)
  const [showScrollTop, setShowScrollTop] = useState(false)

  useEffect(() => {
    const updateVisibility = () => setShowScrollTop(window.scrollY > 360)
    updateVisibility()
    window.addEventListener('scroll', updateVisibility, { passive: true })
    return () => window.removeEventListener('scroll', updateVisibility)
  }, [])

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setResult(null)
    setBusy(true)
    try {
      const created = await request<UrlRecord>('/api/urls', {
        method: 'POST',
        body: JSON.stringify({ originalUrl, shortCode: shortCode || null }),
      })
      setResult(created)
    } catch (submitError) {
      setError(getErrorMessage(submitError))
    } finally {
      setBusy(false)
    }
  }

  async function copyLink() {
    if (!result) return
    try {
      await navigator.clipboard.writeText(result.shortUrl)
      setCopied(true)
    } catch {
      setError(translate('ไม่สามารถคัดลอกได้ กรุณาคัดลอกลิงก์ด้วยตนเอง'))
    }
  }

  return (
    <div className="home-page">
      <section className="landing-hero">
        <div className="hero-section">
          <div className="hero-copy">
            <span className="hero-badge"><span className="badge-spark">✳</span> {translate('เครื่องมือย่อลิงก์', 'SHORTURL / LINK STUDIO')}</span>
            <h1>{translate('ลิงก์สั้น', 'Short links')}<br /><span>{translate('แชร์ง่ายขึ้น', 'made simple.')}</span></h1>
            <p>{translate('เปลี่ยน URL ยาวให้เป็นลิงก์สั้น แชร์ได้ทันที และจัดการลิงก์กับยอดคลิกได้ในบัญชีของคุณ', 'Turn a long URL into a short link, share it anywhere, and manage links and click totals from your account.')}</p>
            <div className="hero-actions">
              <a href="#shorten" className="button">{translate('เริ่มย่อลิงก์', 'Shorten a link')} <span aria-hidden="true">↘</span></a>
              {!authenticated && <Link to="/register" className="button button-light">{translate('สร้างบัญชี', 'Create an account')} <span aria-hidden="true">→</span></Link>}
            </div>
            <div className="hero-proof"><span className="proof-avatars" aria-hidden="true">✓</span><span>{translate('เริ่มย่อลิงก์ได้โดยไม่ต้องสมัคร', 'Shorten links without signing up')}</span></div>
          </div>

          <div className="hero-art" role="img" aria-label={translate('ตัวอย่างหน้าจอจัดการลิงก์', 'ShortURL dashboard preview')}>
            <div className="browser-window">
              <div className="browser-bar">
                <div className="browser-dots"><i /><i /><i /></div>
                <span>SHORTURL / PREVIEW</span>
                <span className="browser-lock">⌑</span>
              </div>
              <div className="preview-content">
                <div className="preview-sidebar">
                  <span className="preview-logo">S</span>
                  <i className="active">↗</i><i>▤</i><i>◌</i><i>⚙</i>
                </div>
                <div className="preview-main">
                  <div className="preview-heading">
                    <div><span>YOUR WORKSPACE</span><strong>{translate('ลิงก์ของฉัน', 'My links')}</strong></div>
                    <b>+ {translate('สร้างลิงก์', 'New link')}</b>
                  </div>
                  <div className="preview-stat-row">
                    <div className="preview-stat"><span>YOUR LINKS</span><strong>Manage</strong><small>{translate('จัดการลิงก์ของคุณ', 'All in one place')}</small></div>
                    <div className="preview-stat preview-stat-sage"><span>CLICK TOTALS</span><strong>Track</strong><small>{translate('ดูยอดคลิกแต่ละลิงก์', 'See clicks by link')}</small></div>
                  </div>
                  <div className="preview-chart">
                    <div className="chart-caption"><strong>Link activity</strong><span>{translate('ตัวอย่างหน้าจอ', 'Preview')}</span></div>
                    <div className="chart-bars"><i /><i /><i /><i /><i /><i /><i /><i /><i /><i /><i /><i /></div>
                    <div className="chart-days"><span>{translate('ยอดคลิกแสดงแยกตามลิงก์', 'Click totals shown by link')}</span></div>
                  </div>
                  <div className="preview-link-row"><span className="preview-link-icon">↗</span><span><b>short.url/your-link</b><small>example.com/your/long/url</small></span><strong>↗</strong></div>
                </div>
              </div>
            </div>
            <div className="preview-sticker">{translate('แชร์ได้ทันที', 'READY TO SHARE')}<span>↗</span></div>
          </div>
        </div>

        <section className="shorten-zone" id="shorten">
          <div className="shorten-card">
            <div className="section-title">
              <span className="section-icon">↗</span>
              <div>
                <h2>{translate('ย่อลิงก์ของคุณ')}</h2>
                <p>{translate('วาง URL ยาว ๆ แล้วรับลิงก์สั้นได้ทันที')}</p>
              </div>
            </div>
            <form className="shorten-form" onSubmit={(event) => void handleSubmit(event)}>
              <label className="sr-only" htmlFor="home-url">{translate('URL ที่ต้องการย่อ')}</label>
              <input
                id="home-url"
                type="url"
                placeholder="https://example.com/your/long/url"
                value={originalUrl}
                onChange={(event) => setOriginalUrl(event.target.value)}
                required
              />
              <label className="sr-only" htmlFor="home-code">{translate('กำหนดชื่อย่อเอง (ไม่บังคับ)')}</label>
              <input
                id="home-code"
                className="alias-input"
                type="text"
                placeholder={translate('ชื่อย่อ (ไม่บังคับ)')}
                value={shortCode}
                onChange={(event) => setShortCode(event.target.value)}
                pattern="[A-Za-z0-9_-]{3,50}"
                title={translate('ใช้ a-z, A-Z, 0-9, _ หรือ - จำนวน 3-50 ตัว')}
                maxLength={50}
              />
              <button type="submit" className="button" disabled={busy}>
                {busy ? translate('กำลังสร้าง...') : translate('สร้างลิงก์สั้น')}
              </button>
            </form>
            <p className="form-hint">{translate('Custom alias ใช้ตัวอักษร a-z, A-Z, 0-9, _ หรือ - ความยาว 3–50 ตัว')}</p>
            {error && <Alert kind="error">{error}</Alert>}
            {result && (
              <Alert kind="success">
                <div className="result-dialog-content">
                  <div>
                    <span className="result-label">{translate('ลิงก์ของคุณพร้อมแล้ว')}</span>
                    <a href={result.shortUrl} target="_blank" rel="noreferrer">{result.shortUrl}</a>
                  </div>
                  <button type="button" className="button button-outline" onClick={() => void copyLink()}>
                    {copied ? translate('คัดลอกแล้ว ✓') : translate('คัดลอกลิงก์')}
                  </button>
                </div>
              </Alert>
            )}
            <div className="guest-note">
              <span aria-hidden="true">✦</span>
              {authenticated
                ? translate('ลิงก์นี้จะถูกบันทึกไว้ในบัญชีของคุณ')
                : <>{translate('ใช้งานแบบ Guest ได้ หรือ')} <Link to="/register">{translate('สมัครสมาชิก')}</Link> {translate('เพื่อจัดการลิงก์ภายหลัง')}</>}
            </div>
          </div>
          <span className="shorten-note">{translate('ไม่ต้องสมัครสมาชิกก็เริ่มได้', 'NO ACCOUNT NEEDED TO GET STARTED')}</span>
        </section>
      </section>

      <div className="marquee" aria-label={translate('รวดเร็ว ปลอดภัย พร้อมแชร์', 'Shorter. Smarter. Shareable.')}>
        <div className="marquee-track" aria-hidden="true">
          <span>SHORTER LINKS</span><i>✳</i><span>LESS CLUTTER</span><i>✳</i><span>MORE SHARING</span><i>✳</i><span>SHORTER LINKS</span><i>✳</i><span>LESS CLUTTER</span><i>✳</i><span>MORE SHARING</span><i>✳</i>
        </div>
      </div>

      <section className="comparison-section">
        <div className="section-heading">
          <span className="eyebrow">{translate('ลิงก์ยาว ๆ เป็นเรื่องของเมื่อวาน', 'THE LINK SHOULD NOT BE THE LONGEST PART')}</span>
          <h2>{translate('แชร์แบบไม่ต้องคิดเยอะ', 'Good links get out of the way.')}</h2>
        </div>
        <div className="comparison-grid">
          <article className="comparison-card comparison-problem">
            <span className="comparison-kicker">{translate('ก่อนย่อ', 'BEFORE')}</span>
            <h3>{translate('ลิงก์ยาวจนอ่านไม่รู้เรื่อง', 'The long version')}</h3>
            <div className="long-url-sample">https://example.com/products/summer-collection?source=social&amp;campaign=launch</div>
            <ul>
              <li><span>×</span>{translate('ยากต่อการแชร์และจดจำ', 'Hard to remember or share')}</li>
              <li><span>×</span>{translate('ดูไม่เป็นระเบียบในโพสต์', 'Clutters up your message')}</li>
            </ul>
          </article>
          <article className="comparison-card comparison-solution">
            <span className="comparison-kicker">{translate('หลังย่อ', 'AFTER')}</span>
            <h3>{translate('สั้น ชัด พร้อมแชร์', 'Short. Clear. Yours.')}</h3>
            <div className="short-url-sample"><span>↗</span> short.url/summer</div>
            <ul>
              <li><span>✓</span>{translate('แชร์ได้ทุกที่อย่างมั่นใจ', 'Easy to share, anywhere')}</li>
              <li><span>✓</span>{translate('ติดตามยอดคลิกได้ในบัญชี', 'Track clicks from your workspace')}</li>
            </ul>
          </article>
        </div>
      </section>

      <section className="features-section" id="features">
        <div className="section-heading">
          <span className="eyebrow">{translate('เครื่องมือเล็ก ๆ ที่ทำได้มากกว่า', 'SMALL TOOL. BIG DIFFERENCE.')}</span>
          <h2>{translate('ทุกอย่างที่ลิงก์ของคุณต้องการ', 'Everything your links need.')}</h2>
        </div>
        <div className="feature-grid" aria-label={translate('คุณสมบัติ')}>
          <FeatureCard icon="⚡" title={translate('รวดเร็วทันใจ')} text={translate('สร้างลิงก์สั้นได้ในไม่กี่วินาที พร้อมแชร์ทันที')} />
          <FeatureCard icon="◎" title={translate('ติดตามสถิติ')} text={translate('ดูยอดคลิกของลิงก์แต่ละรายการได้จาก Dashboard')} />
          <FeatureCard icon="⌁" title={translate('จัดการง่าย')} text={translate('แก้ไข ปรับแต่ง และลบลิงก์ได้ทุกเมื่อ')} />
        </div>
      </section>

      <section className="steps-section" id="how-it-works" aria-labelledby="steps-heading">
        <div className="section-heading">
          <span className="eyebrow">{translate('เริ่มต้นได้ในไม่กี่ขั้นตอน', 'HOW IT WORKS')}</span>
          <h2 id="steps-heading">{translate('จากลิงก์ยาว สู่ลิงก์พร้อมแชร์', 'From long URL to ready-to-share.')}</h2>
        </div>
        <div className="steps-grid">
          <article className="step-card">
            <span className="step-symbol">↗</span>
            <h3>{translate('วาง URL ต้นฉบับ', 'Paste your URL')}</h3>
            <p>{translate('ใส่ URL ที่ต้องการย่อลงในช่องสร้างลิงก์', 'Add the long URL you want to shorten.')}</p>
          </article>
          <article className="step-card">
            <span className="step-symbol">⌁</span>
            <h3>{translate('เลือกชื่อย่อ', 'Choose an alias')}</h3>
            <p>{translate('กำหนดชื่อย่อเองก็ได้ หรือเว้นว่างให้ระบบสร้างให้อัตโนมัติ', 'Set a custom alias or leave it blank to generate one automatically.')}</p>
          </article>
          <article className="step-card">
            <span className="step-symbol">✓</span>
            <h3>{translate('สร้างแล้วแชร์', 'Create and share')}</h3>
            <p>{translate('สร้างลิงก์สั้น แล้วคัดลอกไปแชร์ได้ทันที', 'Create your short link, then copy and share it.')}</p>
          </article>
        </div>
      </section>

      <section className="trust-section" aria-labelledby="trust-heading">
        <div className="trust-copy">
          <span className="eyebrow">{translate('ออกแบบมาให้ใช้งานตรงไปตรงมา', 'MADE TO KEEP THINGS SIMPLE')}</span>
          <h2 id="trust-heading">{translate('เริ่มแบบ Guest หรือจัดการต่อในบัญชีของคุณ', 'Start as a guest. Keep managing in your account.')}</h2>
          <p>{translate('ย่อลิงก์ได้โดยไม่ต้องสมัครสมาชิก หากต้องการบันทึกและจัดการลิงก์ภายหลัง ให้สร้างบัญชีและเข้าสู่ระบบก่อนใช้งาน', 'Shorten links without an account. Sign in when you want links saved to your account for later management.')}</p>
        </div>
        <div className="trust-facts">
          <div><span>✓</span><p><strong>{translate('เริ่มได้ทันที', 'Start right away')}</strong>{translate('ย่อลิงก์แบบ Guest ได้', 'Shorten links as a guest.')}</p></div>
          <div><span>✓</span><p><strong>{translate('เก็บลิงก์ในบัญชี', 'Keep links in your account')}</strong>{translate('ลิงก์ที่สร้างขณะเข้าสู่ระบบจะอยู่ในบัญชีของคุณ', 'Links created while signed in are saved to your account.')}</p></div>
          <div><span>✓</span><p><strong>{translate('ดูยอดคลิก', 'See click totals')}</strong>{translate('ติดตามยอดคลิกของลิงก์จากหน้า Dashboard', 'View each link’s click total in your dashboard.')}</p></div>
        </div>
      </section>

      <section className="use-cases-section" aria-labelledby="use-cases-heading">
        <div className="section-heading">
          <span className="eyebrow">{translate('ใช้งานได้หลายแบบ', 'MADE FOR THE WAY YOU SHARE')}</span>
          <h2 id="use-cases-heading">{translate('ลิงก์สั้นสำหรับทุกที่ที่คุณแชร์', 'One short link, wherever you share.')}</h2>
        </div>
        <div className="use-cases-grid">
          <article className="use-case-card use-case-personal">
            <span className="persona-badge">{translate('ส่วนตัว', 'PERSONAL')}</span>
            <span className="use-case-icon">↗</span>
            <h3>{translate('แชร์ในแชตและโพสต์', 'Messages & posts')}</h3>
            <p>{translate('ทำให้ URL ที่ส่งต่อกระชับ อ่านง่าย และพร้อมแชร์', 'Keep the links you share in messages and posts short and easy to read.')}</p>
          </article>
          <article className="use-case-card use-case-business">
            <span className="persona-badge">{translate('ธุรกิจ', 'BUSINESS')}</span>
            <span className="use-case-icon">⌁</span>
            <h3>{translate('ลิงก์สำหรับลูกค้า', 'Customer links')}</h3>
            <p>{translate('กำหนดชื่อย่อเอง เพื่อให้ลิงก์ที่แชร์จดจำได้ง่ายขึ้น', 'Choose a custom alias to make a shared link easier to recognize.')}</p>
          </article>
          <article className="use-case-card use-case-campaign">
            <span className="persona-badge">{translate('แคมเปญ', 'CAMPAIGNS')}</span>
            <span className="use-case-icon">◎</span>
            <h3>{translate('ติดตามลิงก์ที่แชร์', 'Track shared links')}</h3>
            <p>{translate('จัดการลิงก์และตรวจดูยอดคลิกจาก Dashboard', 'Manage links and view click totals in your dashboard.')}</p>
          </article>
        </div>
      </section>

      <section className="persona-stories-section" aria-labelledby="persona-stories-heading">
        <div className="section-heading">
          <span className="eyebrow">{translate('ตัวอย่างรูปแบบการใช้งาน', 'ILLUSTRATIVE USER PROFILES')}</span>
          <h2 id="persona-stories-heading">{translate('เรื่องราวตัวอย่างจากผู้ใช้แต่ละแบบ', 'A few ways people can use ShortURL.')}</h2>
        </div>
        <p className="persona-stories-note">{translate('ตั้งแต่แชร์ลิงก์ในโพสต์ ไปจนถึงจัดการและดูยอดคลิกในบัญชี', 'From sharing links in posts to managing them and checking click totals in your account.')}</p>
        <div className="persona-stories-grid">
          <article className="persona-story-card">
            <span className="persona-badge">{translate('ร้านค้าออนไลน์', 'ONLINE SHOP')}</span>
            <h3>{translate('มินตรา · ร้าน Pine & Paper', 'Mintara · Pine & Paper')}</h3>
            <p className="persona-quote">{translate('“ปกติส่งลิงก์สินค้าให้ลูกค้าแล้วมันยาวมาก พอย่อแล้วดูเรียบร้อยขึ้น ตั้งชื่อเองได้ด้วย ชอบเลยค่ะ”', '“Product links used to look so long. Now they look tidier, and I can choose my own alias too.”')}</p>
          </article>
          <article className="persona-story-card">
            <span className="persona-badge">{translate('คอนเทนต์', 'CONTENT')}</span>
            <h3>{translate('นนท์ · ครีเอเตอร์อิสระ', 'Non · Independent creator')}</h3>
            <p className="persona-quote">{translate('“เวลาแปะลิงก์ในโพสต์ก็ไม่ยาวจนรก อ่านง่ายขึ้นเยอะ”', '“The links I add to posts no longer look messy, and they’re much easier to read.”')}</p>
          </article>
          <article className="persona-story-card">
            <span className="persona-badge">{translate('การตลาด', 'MARKETING')}</span>
            <h3>{translate('แพรว · ทีมคอนเทนต์', 'Praew · Content team')}</h3>
            <p className="persona-quote">{translate('“รวมลิงก์ที่ทำไว้ในบัญชีเดียว แล้วเช็กยอดคลิกแยกแต่ละลิงก์ได้ สะดวกดีค่ะ”', '“I can keep links in one account and check clicks for each one. It’s convenient.”')}</p>
          </article>
        </div>
      </section>

      <section className="faq-section" id="faq" aria-labelledby="faq-heading">
        <div className="section-heading">
          <span className="eyebrow">{translate('คำถามที่พบบ่อย', 'GOOD TO KNOW')}</span>
          <h2 id="faq-heading">{translate('มีข้อสงสัยไหม?', 'A few quick answers.')}</h2>
        </div>
        <div className="faq-list">
          <details className="faq-item">
            <summary>{translate('ต้องสมัครสมาชิกก่อนย่อลิงก์หรือไม่?', 'Do I need an account to shorten a link?')}</summary>
            <p>{translate('ไม่ต้องสมัครสมาชิกก็ย่อลิงก์แบบ Guest ได้ หากต้องการเก็บลิงก์ไว้จัดการภายหลัง ให้สร้างบัญชีและเข้าสู่ระบบก่อนสร้างลิงก์', 'No. You can shorten a link as a guest. To save and manage links later, create an account and sign in before creating them.')}</p>
          </details>
          <details className="faq-item">
            <summary>{translate('ตั้งชื่อย่อลิงก์เองได้ไหม?', 'Can I choose a custom alias?')}</summary>
            <p>{translate('ได้ โดยใช้ตัวอักษร a-z, A-Z, ตัวเลข, _ หรือ - ความยาว 3–50 ตัว หรือเว้นว่างเพื่อให้ระบบสร้างชื่อย่อให้อัตโนมัติ', 'Yes. Use 3–50 letters, numbers, underscores, or hyphens. Leave it blank to generate an alias automatically.')}</p>
          </details>
          <details className="faq-item">
            <summary>{translate('ดูจำนวนคลิกของลิงก์ได้ที่ไหน?', 'Where can I see link clicks?')}</summary>
            <p>{translate('เมื่อสร้างลิงก์ขณะเข้าสู่ระบบ คุณสามารถดูยอดคลิกของแต่ละลิงก์ได้จาก Dashboard', 'When signed in, you can view the click total for each saved link in your dashboard.')}</p>
          </details>
        </div>
      </section>

      <section className="final-cta">
        <span className="eyebrow">{translate('พร้อมแชร์หรือยัง?', 'READY WHEN YOU ARE')}</span>
        <h2>{translate('เริ่มจากลิงก์ถัดไปของคุณ', 'Make your next link a short one.')}</h2>
        <p>{translate('วาง URL แล้วสร้างลิงก์สั้นได้เลย', 'Paste a URL to create a short link.')}</p>
        <a className="button" href="#shorten">{translate('ย่อลิงก์ของคุณ', 'Shorten a link')} <span aria-hidden="true">↗</span></a>
      </section>
      <button
        className={`back-to-top${showScrollTop ? ' is-visible' : ''}`}
        type="button"
        aria-label={translate('กลับขึ้นด้านบน', 'Scroll to top')}
        title={translate('กลับขึ้นด้านบน', 'Scroll to top')}
        aria-hidden={!showScrollTop}
        tabIndex={showScrollTop ? 0 : -1}
        onClick={() => window.scrollTo({
          top: 0,
          behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth',
        })}
      >
        <span aria-hidden="true">↑</span>
      </button>
    </div>
  )
}

function FeatureCard({ icon, title, text }: { icon: string; title: string; text: string }) {
  return (
    <article className="feature-card">
      <span className="feature-icon">{icon}</span>
      <h3>{title}</h3>
      <p>{text}</p>
    </article>
  )
}

function AuthLayout({ children, title, description }: PropsWithChildren<{ title: string; description: string }>) {
  return (
    <section className="auth-page">
      <div className="auth-card">
        <span className="auth-mark">⚡</span>
        <h1>{title}</h1>
        <p className="auth-description">{description}</p>
        {children}
      </div>
    </section>
  )
}

function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const url = new URL(window.location.href)
  const returnTo = url.searchParams.get('returnTo') || '/dashboard'
  const passwordChanged = url.searchParams.get('changed') === 'password'
  const [email, setEmail] = useState(() => localStorage.getItem('shorturl.remembered-email') ?? '')
  const [password, setPassword] = useState('')
  const [rememberAccount, setRememberAccount] = useState(() => Boolean(localStorage.getItem('shorturl.remembered-email')))
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setBusy(true)
    try {
      await login(email, password, rememberAccount)
      if (rememberAccount) localStorage.setItem('shorturl.remembered-email', email)
      else localStorage.removeItem('shorturl.remembered-email')
      navigate(returnTo.startsWith('/') ? returnTo : '/dashboard')
    } catch (loginError) {
      setError(getErrorMessage(loginError))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title={translate('ยินดีต้อนรับกลับ')} description={translate('เข้าสู่ระบบเพื่อจัดการลิงก์ของคุณ')}>
      {passwordChanged && <Alert kind="success">{translate('เปลี่ยนรหัสผ่านเรียบร้อยแล้ว กรุณาเข้าสู่ระบบอีกครั้ง', 'Your password has been changed. Please sign in again.')}</Alert>}
      <form className="form-stack" onSubmit={(event) => void handleSubmit(event)}>
        <FormField label={translate('อีเมล')} type="email" autoComplete="email" value={email} onChange={setEmail} required />
        <FormField label={translate('รหัสผ่าน')} type="password" autoComplete="current-password" value={password} onChange={setPassword} required />
        {error && <Alert kind="error">{error}</Alert>}
        <div className="login-options">
          <label className="remember-account">
            <input
              type="checkbox"
              checked={rememberAccount}
              onChange={(event) => {
                const checked = event.target.checked
                setRememberAccount(checked)
                if (!checked) localStorage.removeItem('shorturl.remembered-email')
              }}
            />
            <span>{translate('จดจำบัญชีนี้', 'Remember me')}</span>
          </label>
          <Link to="/forgot-password">{translate('ลืมรหัสผ่าน?')}</Link>
        </div>
        <button className="button button-wide" type="submit" disabled={busy}>{busy ? translate('กำลังเข้าสู่ระบบ...') : translate('เข้าสู่ระบบ')}</button>
      </form>
      <p className="auth-switch">{translate('ยังไม่มีบัญชี?')} <Link to="/register">{translate('สมัครสมาชิก')}</Link></p>
      <p className="auth-switch"><Link to="/reactivate">{translate('เปิดใช้งานบัญชีอีกครั้ง')}</Link></p>
    </AuthLayout>
  )
}

function RegisterPage() {
  const { request } = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [captcha, setCaptcha] = useState<CaptchaProof | null>(null)
  const [captchaKey, setCaptchaKey] = useState(0)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    if (password !== confirmPassword) {
      setError(translate('รหัสผ่านทั้งสองช่องไม่ตรงกัน', 'The passwords do not match.'))
      return
    }
    if (!captcha) {
      setError(translate('โปรดยืนยัน CAPTCHA ก่อนสมัครสมาชิก', 'Please complete CAPTCHA verification before creating an account.'))
      return
    }
    setBusy(true)
    try {
      await request('/api/users/register', {
        method: 'POST',
        body: JSON.stringify({
          email,
          password,
          captchaId: captcha.id,
          captchaProof: captcha.proof,
        }),
      })
      sessionStorage.setItem(pendingVerificationEmailKey, email)
      navigate('/verify-email')
    } catch (registerError) {
      setError(getErrorMessage(registerError))
      setCaptcha(null)
      setCaptchaKey((key) => key + 1)
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title={translate('สร้างบัญชีใหม่')} description={translate('สมัครสมาชิกเพื่อบันทึกและจัดการลิงก์ของคุณ')}>
      <form className="form-stack" onSubmit={(event) => void handleSubmit(event)}>
        <FormField label={translate('อีเมล')} type="email" autoComplete="email" value={email} onChange={setEmail} required />
        <FormField
          label={translate('รหัสผ่าน')}
          type="password"
          autoComplete="new-password"
          value={password}
          onChange={setPassword}
          minLength={8}
          maxLength={72}
          pattern="(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{8,72}"
          hint={translate('อย่างน้อย 8 ตัว มีตัวพิมพ์เล็ก/ใหญ่ ตัวเลข และอักขระพิเศษ')}
          invalidMessage={translate('รหัสผ่านต้องมีอย่างน้อย 8 ตัว และประกอบด้วยตัวพิมพ์เล็ก ตัวพิมพ์ใหญ่ ตัวเลข และอักขระพิเศษ', 'Use at least 8 characters with an uppercase letter, a lowercase letter, a number, and a symbol.')}
          required
        />
        <FormField
          label={translate('ยืนยันรหัสผ่าน', 'Confirm password')}
          type="password"
          autoComplete="new-password"
          value={confirmPassword}
          onChange={setConfirmPassword}
          error={confirmPassword && password !== confirmPassword
            ? translate('รหัสผ่านทั้งสองช่องไม่ตรงกัน', 'The passwords do not match.')
            : ''}
          required
        />
        <CaptchaWidget key={captchaKey} onVerified={setCaptcha} />
        {error && <Alert kind="error">{error}</Alert>}
        <button className="button button-wide" type="submit" disabled={busy}>{busy ? translate('กำลังสมัคร...') : translate('สมัครสมาชิก')}</button>
      </form>
      <p className="auth-switch">{translate('มีบัญชีแล้ว?')} <Link to="/login">{translate('เข้าสู่ระบบ')}</Link></p>
    </AuthLayout>
  )
}

function VerifyEmailPage({ url }: { url: URL }) {
  const { request, clearSession } = useAuth()
  const token = url.searchParams.get('token')
  const [email, setEmail] = useState(() => sessionStorage.getItem(pendingVerificationEmailKey) ?? '')
  const verificationRequest = useRef<Promise<MessageResponse> | null>(null)
  const [state, setState] = useState<'loading' | 'success' | 'error'>(token ? 'loading' : 'success')
  const [message, setMessage] = useState(token ? '' : translate(
    'เราส่งลิงก์ยืนยันไปยังอีเมลของคุณแล้ว กรุณาตรวจสอบกล่องจดหมาย',
    'We sent a verification link to your email address. Please check your inbox.',
  ))
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    if (!token) return
    let active = true
    verificationRequest.current ??= request<MessageResponse>(
      `/api/users/verify-email?token=${encodeURIComponent(token)}`,
    )
    verificationRequest.current
      .then((response) => {
        if (active) {
          if (response.emailChanged) clearSession()
          else {
            sessionStorage.removeItem(pendingVerificationEmailKey)
            setEmail('')
          }
          setMessage(response.message)
          setState('success')
        }
      })
      .catch((error: unknown) => {
        if (active) {
          setMessage(getErrorMessage(error))
          setState('error')
        }
      })
    return () => { active = false }
  }, [token, request, clearSession])

  async function resend() {
    if (!email) return
    setBusy(true)
    try {
      const response = await request<MessageResponse>('/api/users/resend-verification', {
        method: 'POST',
        body: JSON.stringify({ email }),
      })
      setMessage(response.message)
      setState('success')
    } catch (error) {
      setMessage(getErrorMessage(error))
      setState('error')
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title={state === 'loading' ? translate('กำลังยืนยันอีเมล') : state === 'error' ? translate('ยืนยันอีเมลไม่สำเร็จ') : translate('ตรวจสอบอีเมลของคุณ')} description={translate('การยืนยันอีเมลช่วยปกป้องบัญชีของคุณ')}>
      <Alert key={`${state}-${message}`} kind={state === 'error' ? 'error' : state === 'loading' ? 'info' : 'success'}>
        {state === 'loading' ? translate('กำลังตรวจสอบ Token...') : translate(message)}
      </Alert>
      {!token && email && (
        <button className="button button-wide spaced-top" type="button" onClick={() => void resend()} disabled={busy}>
          {busy ? translate('กำลังส่ง...') : translate('ส่งอีเมลยืนยันอีกครั้ง')}
        </button>
      )}
      <div className="auth-actions"><Link to="/login" className="button button-wide">{translate('ไปหน้าเข้าสู่ระบบ')}</Link></div>
    </AuthLayout>
  )
}

function ForgotPasswordPage() {
  const { request } = useAuth()
  const [email, setEmail] = useState('')
  const [captcha, setCaptcha] = useState<CaptchaProof | null>(null)
  const [captchaKey, setCaptchaKey] = useState(0)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    if (!captcha) {
      setError(translate('โปรดยืนยัน CAPTCHA ก่อนขอลิงก์รีเซ็ตรหัสผ่าน', 'Please complete CAPTCHA verification before requesting a reset link.'))
      return
    }
    setBusy(true)
    try {
      const response = await request<MessageResponse>('/api/auth/forgot-password', {
        method: 'POST',
        body: JSON.stringify({
          email,
          captchaId: captcha.id,
          captchaProof: captcha.proof,
        }),
      })
      setMessage(response.message)
    } catch (submitError) {
      setError(getErrorMessage(submitError))
      setCaptcha(null)
      setCaptchaKey((key) => key + 1)
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title={translate('ลืมรหัสผ่าน?')} description={translate('กรอกอีเมลที่ใช้สมัคร เราจะส่งขั้นตอนตั้งรหัสผ่านใหม่ให้')}>
      {message ? <Alert kind="success">{translate(message)}</Alert> : (
        <form className="form-stack" onSubmit={(event) => void handleSubmit(event)}>
          <FormField label={translate('อีเมล')} type="email" autoComplete="email" value={email} onChange={setEmail} required />
          <CaptchaWidget key={captchaKey} onVerified={setCaptcha} />
          {error && <Alert kind="error">{error}</Alert>}
          <button className="button button-wide" type="submit" disabled={busy}>{busy ? translate('กำลังส่ง...') : translate('ส่งลิงก์รีเซ็ตรหัสผ่าน')}</button>
        </form>
      )}
      <p className="auth-switch"><Link to="/login">{translate('กลับไปเข้าสู่ระบบ')}</Link></p>
    </AuthLayout>
  )
}

function ResetPasswordPage({ url }: { url: URL }) {
  const { request } = useAuth()
  const navigate = useNavigate()
  const token = url.searchParams.get('token') || ''
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    if (password !== confirmPassword) {
      setError(translate('รหัสผ่านทั้งสองช่องไม่ตรงกัน', 'The passwords do not match.'))
      return
    }
    setBusy(true)
    try {
      await request('/api/auth/reset-password', {
        method: 'POST',
        body: JSON.stringify({ token, newPassword: password }),
      })
      setMessage(translate('ตั้งรหัสผ่านใหม่เรียบร้อยแล้ว กรุณาเข้าสู่ระบบอีกครั้ง'))
    } catch (submitError) {
      setError(getErrorMessage(submitError))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title={translate('ตั้งรหัสผ่านใหม่')} description={translate('เลือก password ใหม่ที่คาดเดาได้ยาก')}>
      {!token ? <Alert kind="error">{translate('ไม่พบ Token สำหรับตั้งรหัสผ่าน กรุณาเปิดลิงก์จากอีเมลอีกครั้ง')}</Alert> : message ? (
        <>
          <Alert kind="success">{translate(message)}</Alert>
          <button className="button button-wide spaced-top" type="button" onClick={() => navigate('/login')}>{translate('ไปหน้าเข้าสู่ระบบ')}</button>
        </>
      ) : (
        <form className="form-stack" onSubmit={(event) => void handleSubmit(event)}>
          <FormField
            label={translate('รหัสผ่านใหม่')}
            type="password"
            autoComplete="new-password"
            value={password}
            onChange={setPassword}
            minLength={8}
            maxLength={72}
            pattern="(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{8,72}"
            hint={translate('อย่างน้อย 8 ตัว มีตัวพิมพ์เล็ก/ใหญ่ ตัวเลข และอักขระพิเศษ')}
            invalidMessage={translate('รหัสผ่านต้องมีอย่างน้อย 8 ตัว และประกอบด้วยตัวพิมพ์เล็ก ตัวพิมพ์ใหญ่ ตัวเลข และอักขระพิเศษ', 'Use at least 8 characters with an uppercase letter, a lowercase letter, a number, and a symbol.')}
            required
          />
          <FormField
            label={translate('ยืนยันรหัสผ่าน', 'Confirm password')}
            type="password"
            autoComplete="new-password"
            value={confirmPassword}
            onChange={setConfirmPassword}
            error={confirmPassword && password !== confirmPassword
              ? translate('รหัสผ่านทั้งสองช่องไม่ตรงกัน', 'The passwords do not match.')
              : ''}
            required
          />
          {error && <Alert kind="error">{error}</Alert>}
          <button className="button button-wide" type="submit" disabled={busy}>{busy ? translate('กำลังบันทึก...') : translate('ตั้งรหัสผ่านใหม่')}</button>
        </form>
      )}
    </AuthLayout>
  )
}

function ReactivatePage() {
  const { request } = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setBusy(true)
    try {
      await request('/api/users/reactivate', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
      })
      navigate('/login')
    } catch (submitError) {
      setError(getErrorMessage(submitError))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout title={translate('เปิดใช้งานบัญชีอีกครั้ง')} description={translate('กรอกอีเมลและรหัสผ่านเดิมเพื่อเปิดใช้งานบัญชี')}>
      <form className="form-stack" onSubmit={(event) => void handleSubmit(event)}>
        <FormField label={translate('อีเมล')} type="email" value={email} onChange={setEmail} autoComplete="email" required />
        <FormField label={translate('รหัสผ่าน')} type="password" value={password} onChange={setPassword} autoComplete="current-password" required />
        {error && <Alert kind="error">{error}</Alert>}
        <button className="button button-wide" type="submit" disabled={busy}>{busy ? translate('กำลังเปิดใช้งาน...') : translate('เปิดใช้งานบัญชี')}</button>
      </form>
    </AuthLayout>
  )
}

function DashboardPage() {
  const { request } = useAuth()
  const navigate = useNavigate()
  const [urls, setUrls] = useState<UrlRecord[]>([])
  const [search, setSearch] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [deleteTarget, setDeleteTarget] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    request<UrlRecord[]>('/api/urls')
      .then((data) => { if (active) setUrls(data) })
      .catch((loadError: unknown) => { if (active) setError(getErrorMessage(loadError)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [request])

  async function deleteUrl() {
    if (!deleteTarget) return
    const id = deleteTarget
    setDeleteTarget(null)
    try {
      await request(`/api/urls/${id}`, { method: 'DELETE' })
      setUrls((current) => current.filter((url) => url.id !== id))
    } catch (deleteError) {
      setError(getErrorMessage(deleteError))
    }
  }

  const filtered = urls.filter((item) =>
    `${item.shortCode} ${item.originalUrl}`.toLowerCase().includes(search.toLowerCase()),
  )

  return (
    <section className="dashboard-page">
      {deleteTarget && (
        <ConfirmDialog
          message={translate('ลบลิงก์นี้หรือไม่? การกระทำนี้ย้อนกลับไม่ได้')}
          confirmLabel={translate('ลบลิงก์')}
          onCancel={() => setDeleteTarget(null)}
          onConfirm={() => void deleteUrl()}
          danger
        />
      )}
      <PageHeading
        eyebrow={translate('WORKSPACE')}
        title={translate('ลิงก์ของฉัน')}
        description={translate('จัดการลิงก์สั้นทั้งหมดของคุณได้จากที่นี่')}
        action={<button className="button" type="button" onClick={() => navigate('/urls/new')}>{translate('＋ สร้างลิงก์')}</button>}
      />
      <div className="dashboard-stats">
        <StatCard label={translate('ลิงก์ทั้งหมด')} value={urls.length.toString()} icon="↗" />
        <StatCard label={translate('กำลังแสดง')} value={filtered.length.toString()} icon="⌕" />
        <StatCard label={translate('บัญชี')} value={translate('สมาชิก')} icon="◉" />
      </div>
      <div className="toolbar">
        <div className="search-field"><span aria-hidden="true">⌕</span><input aria-label={translate('ค้นหาลิงก์')} value={search} onChange={(event) => setSearch(event.target.value)} placeholder={translate('ค้นหาลิงก์...', 'Search links...')} /></div>
        <Link to="/analytics" className="button button-outline">{translate('ดูสถิติ')}</Link>
      </div>
      {error && <Alert kind="error">{error}</Alert>}
      {loading ? <LoadingState text={translate('กำลังโหลดลิงก์...')} /> : filtered.length === 0 ? (
        <EmptyState
          icon="↗"
          title={translate(search ? 'ไม่พบลิงก์ที่ค้นหา' : 'ยังไม่มีลิงก์ของคุณ')}
          description={translate(search ? 'ลองใช้คำค้นหาอื่น' : 'สร้างลิงก์สั้นแรกเพื่อเริ่มต้นใช้งาน')}
          action={!search && <button className="button" type="button" onClick={() => navigate('/urls/new')}>{translate('สร้างลิงก์แรก')}</button>}
        />
      ) : (
        <div className="url-list">
          {filtered.map((item) => (
            <article className="url-row" key={item.id}>
              <div className="url-row-icon">↗</div>
              <div className="url-row-main">
                <Link to={`/urls/${item.id}`} className="url-short">{item.shortUrl}</Link>
                <p className="url-original" title={item.originalUrl}>{item.originalUrl}</p>
                <span className="url-date">{translate('สร้างเมื่อ')} {formatDate(item.createdAt)}</span>
              </div>
              <div className="url-row-actions">
                <button className="icon-button" title={translate('คัดลอกลิงก์')} aria-label={translate('คัดลอกลิงก์')} onClick={() => void copyToClipboard(item.shortUrl)}>▢</button>
                <Link to={`/urls/${item.id}`} className="button button-small button-outline">{translate('รายละเอียด')}</Link>
                <button className="icon-button danger-icon" title={translate('ลบลิงก์')} aria-label={translate('ลบลิงก์')} onClick={() => setDeleteTarget(item.id)}>×</button>
              </div>
            </article>
          ))}
        </div>
      )}
    </section>
  )
}

function CreateUrlPage() {
  const { request } = useAuth()
  const navigate = useNavigate()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function createUrl(input: UrlInput) {
    setError('')
    setBusy(true)
    try {
      const created = await request<UrlRecord>('/api/urls', {
        method: 'POST',
        body: JSON.stringify(input),
      })
      navigate(`/urls/${created.id}`)
    } catch (createError) {
      setError(getErrorMessage(createError))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="narrow-page">
      <PageHeading eyebrow={translate('NEW LINK')} title={translate('สร้างลิงก์สั้น')} description={translate('กำหนดปลายทาง ชื่อย่อ และวันหมดอายุได้ตามต้องการ')} />
      <div className="panel">
        <UrlEditor onSubmit={createUrl} busy={busy} submitText={translate('สร้างลิงก์')} />
        {error && <Alert kind="error">{error}</Alert>}
      </div>
      <Link to="/dashboard" className="back-link">{translate('← กลับไปยังลิงก์ของฉัน')}</Link>
    </section>
  )
}

interface UrlInput {
  originalUrl: string
  shortCode: string | null
  expiresAt: string | null
}

function UrlEditor({
  initial,
  onSubmit,
  busy,
  submitText,
}: {
  initial?: UrlRecord
  onSubmit: (input: UrlInput) => void | Promise<void>
  busy: boolean
  submitText: string
}) {
  const [originalUrl, setOriginalUrl] = useState(initial?.originalUrl ?? '')
  const [shortCode, setShortCode] = useState(initial?.shortCode ?? '')
  const [expiresAt, setExpiresAt] = useState(toDateTimeLocal(initial?.expiresAt))

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    void onSubmit({
      originalUrl,
      shortCode: shortCode || null,
      expiresAt: expiresAt ? new Date(expiresAt).toISOString() : null,
    })
  }

  return (
    <form className="form-stack" onSubmit={handleSubmit}>
      <FormField label={translate('URL ปลายทาง')} type="url" value={originalUrl} onChange={setOriginalUrl} placeholder="https://example.com/article" required />
      <FormField
        label="Custom alias"
        value={shortCode}
        onChange={setShortCode}
        placeholder="my-custom-link"
        minLength={3}
        maxLength={50}
        pattern="[A-Za-z0-9_-]{3,50}"
        hint={translate('เว้นว่างเพื่อสร้างชื่อย่อให้อัตโนมัติ ใช้ a-z, A-Z, 0-9, _ หรือ -')}
      />
      <FormField label={translate('วันหมดอายุ (ไม่บังคับ)')} type="datetime-local" value={expiresAt} onChange={setExpiresAt} />
      <button className="button button-wide" type="submit" disabled={busy}>{busy ? translate('กำลังบันทึก...') : submitText}</button>
    </form>
  )
}

function UrlDetailPage({ id }: { id: string }) {
  const { request } = useAuth()
  const navigate = useNavigate()
  const [url, setUrl] = useState<UrlRecord | null>(null)
  const [stats, setStats] = useState<UrlStats | null>(null)
  const [editing, setEditing] = useState(false)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [confirmDelete, setConfirmDelete] = useState(false)

  useEffect(() => {
    let active = true
    Promise.all([
      request<UrlRecord>(`/api/urls/${id}`),
      request<UrlStats>(`/api/urls/${id}/stats`),
    ])
      .then(([record, total]) => {
        if (active) {
          setUrl(record)
          setStats(total)
        }
      })
      .catch((loadError: unknown) => { if (active) setError(getErrorMessage(loadError)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [id, request])

  async function updateUrl(input: UrlInput) {
    setError('')
    setBusy(true)
    try {
      const updated = await request<UrlRecord>(`/api/urls/${id}`, {
        method: 'PUT',
        body: JSON.stringify(input),
      })
      setUrl(updated)
      setEditing(false)
      setNotice(translate('บันทึกการเปลี่ยนแปลงแล้ว'))
    } catch (updateError) {
      setError(getErrorMessage(updateError))
    } finally {
      setBusy(false)
    }
  }

  function removeUrl() {
    setConfirmDelete(true)
  }

  async function confirmRemoveUrl() {
    setConfirmDelete(false)
    setBusy(true)
    try {
      await request(`/api/urls/${id}`, { method: 'DELETE' })
      navigate('/dashboard')
    } catch (deleteError) {
      setError(getErrorMessage(deleteError))
    } finally {
      setBusy(false)
    }
  }

  if (loading) return <LoadingState text={translate('กำลังโหลดรายละเอียด...')} />
  if (!url) return <section className="narrow-page"><Alert kind="error">{error || translate('ไม่พบลิงก์นี้')}</Alert><Link to="/dashboard" className="back-link">{translate('← กลับไปยังลิงก์ของฉัน')}</Link></section>

  return (
    <section className="narrow-page">
      {confirmDelete && (
        <ConfirmDialog
          message={translate('ลบลิงก์นี้หรือไม่? การกระทำนี้ย้อนกลับไม่ได้')}
          confirmLabel={translate('ลบลิงก์')}
          onCancel={() => setConfirmDelete(false)}
          onConfirm={() => void confirmRemoveUrl()}
          danger
        />
      )}
      <PageHeading eyebrow={translate('LINK DETAILS')} title={translate('รายละเอียดลิงก์')} description={translate('ดูข้อมูลและสถิติพื้นฐานของลิงก์นี้')} action={<Link to="/dashboard" className="button button-outline">{translate('กลับ')}</Link>} />
      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}
      {editing ? (
        <div className="panel">
          <h2>{translate('แก้ไขลิงก์')}</h2>
          <UrlEditor key={url.id} initial={url} onSubmit={updateUrl} busy={busy} submitText={translate('บันทึกการเปลี่ยนแปลง')} />
          <button className="text-button spaced-top" type="button" onClick={() => setEditing(false)}>{translate('ยกเลิก')}</button>
        </div>
      ) : (
        <div className="panel detail-panel">
          <div className="detail-topline">
            <span className="status-pill">{translate(url.expiresAt ? 'กำหนดวันหมดอายุ' : 'ไม่มีวันหมดอายุ')}</span>
            <button className="button button-outline button-small" type="button" onClick={() => setEditing(true)}>{translate('แก้ไข')}</button>
          </div>
          <h2 className="detail-short">{url.shortUrl}</h2>
          <p className="detail-original">{url.originalUrl}</p>
          <div className="detail-grid">
            <DetailItem label="Custom alias" value={url.shortCode} />
            <DetailItem label={translate('สร้างเมื่อ')} value={formatDate(url.createdAt)} />
            <DetailItem label={translate('วันหมดอายุ')} value={url.expiresAt ? formatDate(url.expiresAt) : translate('ไม่มีวันหมดอายุ')} />
          </div>
          <div className="detail-clicks"><span>{translate('จำนวนคลิกทั้งหมด')}</span><strong>{stats?.totalClicks ?? '—'}</strong></div>
          <div className="detail-actions">
            <button className="button" type="button" onClick={() => void copyToClipboard(url.shortUrl)}>{translate('คัดลอกลิงก์')}</button>
            <a className="button button-outline" href={url.shortUrl} target="_blank" rel="noreferrer">{translate('เปิดลิงก์ ↗')}</a>
            <button className="button button-danger" type="button" disabled={busy} onClick={removeUrl}>{translate('ลบลิงก์')}</button>
          </div>
        </div>
      )}
    </section>
  )
}

function DetailItem({ label, value }: { label: string; value: string }) {
  return <div className="detail-item"><span>{label}</span><strong>{value}</strong></div>
}

function AnalyticsPage() {
  const { request } = useAuth()
  const { language } = useLanguage()
  const [rows, setRows] = useState<Array<{ url: UrlRecord; clicks: number }>>([])
  const [dailyClicks, setDailyClicks] = useState<DailyClick[]>([])
  const [totalClicks, setTotalClicks] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    Promise.all([
      request<UrlRecord[]>('/api/urls'),
      request<AnalyticsResponse>('/api/urls/analytics?days=30'),
    ])
      .then(([urls, analytics]) => {
        const urlsById = new Map(urls.map((url) => [url.id, url]))
        const values = analytics.urls
          .flatMap((row) => {
            const url = urlsById.get(row.id)
            return url ? [{ url, clicks: row.totalClicks }] : []
          })
        if (active) {
          setRows(values)
          setDailyClicks(analytics.dailyClicks)
          setTotalClicks(analytics.totalClicks)
        }
      })
      .catch((loadError: unknown) => { if (active) setError(getErrorMessage(loadError)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [request])

  const maxClicks = Math.max(1, ...rows.map((row) => row.clicks))
  const maxDailyClicks = Math.max(1, ...dailyClicks.map((day) => day.clicks))
  const dateFormatter = new Intl.DateTimeFormat(language === 'th' ? 'th-TH' : 'en-US', {
    day: 'numeric',
    month: 'short',
    timeZone: 'UTC',
  })

  return (
    <section className="dashboard-page">
      <PageHeading eyebrow={translate('ANALYTICS')} title={translate('ภาพรวมสถิติ')} description={translate('ติดตามประสิทธิภาพลิงก์สั้นของคุณ')} action={<Link to="/dashboard" className="button button-outline">{translate('ลิงก์ของฉัน')}</Link>} />
      {error && <Alert kind="error">{error}</Alert>}
      {loading ? <LoadingState text={translate('กำลังโหลดสถิติ...')} /> : (
        <>
          <div className="dashboard-stats">
            <StatCard label={translate('คลิกทั้งหมด')} value={totalClicks.toLocaleString()} icon="◎" />
            <StatCard label={translate('ลิงก์ที่ติดตาม')} value={rows.length.toString()} icon="↗" />
            <StatCard label={translate('คลิกเฉลี่ยต่อลิงก์')} value={rows.length ? (totalClicks / rows.length).toFixed(1) : '0'} icon="⌁" />
          </div>
          <div className="panel analytics-panel">
            <div className="panel-heading"><div><h2>{translate('คลิกรายวัน')}</h2><p>{translate('ยอดคลิกในช่วง 30 วันล่าสุด')}</p></div></div>
            <div className="daily-chart" role="list" aria-label={translate('คลิกรายวัน')}>
              {dailyClicks.map((day, index) => {
                const date = new Date(`${day.date}T00:00:00Z`)
                const showDate = index === 0 || index === dailyClicks.length - 1 || index % 5 === 0
                return (
                  <div className="daily-chart-column" role="listitem" aria-label={`${dateFormatter.format(date)}: ${day.clicks}`} key={day.date}>
                    <span className="daily-chart-count">{day.clicks > 0 ? day.clicks.toLocaleString() : ''}</span>
                    <div className="daily-chart-track">
                      <span style={{ height: day.clicks ? `${Math.max(3, (day.clicks / maxDailyClicks) * 100)}%` : '0%' }} />
                    </div>
                    {showDate ? <time dateTime={day.date}>{dateFormatter.format(date)}</time> : <span aria-hidden="true" />}
                  </div>
                )
              })}
            </div>
          </div>
          <div className="panel analytics-panel">
            <div className="panel-heading"><div><h2>{translate('คลิกแยกตามลิงก์')}</h2><p>{translate('ยอดคลิกรวมตั้งแต่สร้างลิงก์')}</p></div></div>
            {rows.length === 0 ? <EmptyState icon="◎" title={translate('ยังไม่มีข้อมูลสถิติ')} description={translate('สร้างลิงก์เพื่อเริ่มติดตามยอดคลิก')} /> : (
              <div className="bar-list">
                {rows.map(({ url, clicks }) => (
                  <div className="bar-row" key={url.id}>
                    <div className="bar-label"><Link to={`/urls/${url.id}`}>{url.shortCode}</Link><strong>{clicks.toLocaleString()}</strong></div>
                    <div className="bar-track"><span style={{ width: `${Math.max(3, (clicks / maxClicks) * 100)}%` }} /></div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </>
      )}
    </section>
  )
}

function ProfilePage() {
  const { request, logout, clearSession } = useAuth()
  const navigate = useNavigate()
  const [profile, setProfile] = useState<Profile | null>(null)
  const [newEmail, setNewEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmEmail, setConfirmEmail] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [confirmAction, setConfirmAction] = useState<'deactivate' | 'delete' | null>(null)

  useEffect(() => {
    let active = true
    request<Profile>('/api/users/me')
      .then((value) => { if (active) { setProfile(value); setNewEmail(value.email) } })
      .catch((loadError: unknown) => { if (active) setError(getErrorMessage(loadError)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [request])

  async function changeEmail(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setNotice('')
    setBusy(true)
    try {
      const response = await request<MessageResponse>('/api/users/me/email', {
        method: 'PUT',
        body: JSON.stringify({ newEmail }),
      })
      setNotice(translate(response.message))
    } catch (changeError) {
      setError(getErrorMessage(changeError))
    } finally {
      setBusy(false)
    }
  }

  function deactivate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setConfirmAction('deactivate')
  }

  async function confirmDeactivate() {
    setConfirmAction(null)
    setError('')
    setNotice('')
    setBusy(true)
    try {
      await request('/api/users/me/deactivate', {
        method: 'POST',
        body: JSON.stringify({ password }),
      })
      await logout()
      navigate('/')
    } catch (deactivateError) {
      setError(getErrorMessage(deactivateError))
    } finally {
      setBusy(false)
    }
  }

  function deleteAccount(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setConfirmAction('delete')
  }

  async function confirmDeleteAccount() {
    setConfirmAction(null)
    setError('')
    setNotice('')
    setBusy(true)
    try {
      await request('/api/users/me', {
        method: 'DELETE',
        body: JSON.stringify({ password, confirmEmail }),
      })
      clearSession()
      navigate('/')
    } catch (deleteError) {
      setError(getErrorMessage(deleteError))
    } finally {
      setBusy(false)
    }
  }

  if (loading) return <LoadingState text={translate('กำลังโหลดข้อมูลบัญชี...')} />

  return (
    <section className="narrow-page">
      {confirmAction && (
        <ConfirmDialog
          message={confirmAction === 'deactivate'
            ? translate('ปิดใช้งานบัญชีนี้หรือไม่? คุณสามารถเปิดใช้งานอีกครั้งได้ภายหลัง')
            : translate('ลบบัญชีและลิงก์ทั้งหมดอย่างถาวรหรือไม่?')}
          confirmLabel={translate(confirmAction === 'deactivate' ? 'ปิดใช้งานบัญชี' : 'ลบบัญชีถาวร')}
          onCancel={() => setConfirmAction(null)}
          onConfirm={() => void (confirmAction === 'deactivate' ? confirmDeactivate() : confirmDeleteAccount())}
          danger
        />
      )}
      <PageHeading eyebrow={translate('ACCOUNT')} title={translate('ข้อมูลบัญชี')} description={translate('ดูข้อมูลส่วนตัวและตั้งค่าความปลอดภัยของบัญชี')} />
      {error && <Alert kind="error">{error}</Alert>}
      {notice && <Alert kind="success">{notice}</Alert>}
      {profile && (
        <>
          <div className="panel profile-summary">
            <div className="avatar">{profile.email.charAt(0).toUpperCase()}</div>
            <div><h2>{profile.email}</h2><small>{translate('สมาชิกตั้งแต่')} {formatDate(profile.createdAt)}</small></div>
          </div>
          <div className="panel account-panel">
            <div className="panel-heading"><div><h2>{translate('เปลี่ยนอีเมล')}</h2><p>{translate('ต้องยืนยันอีเมลใหม่ก่อนจึงจะเปลี่ยนบัญชี')}</p></div></div>
            <form className="form-stack" onSubmit={(event) => void changeEmail(event)}>
              <FormField label={translate('อีเมลใหม่')} type="email" value={newEmail} onChange={setNewEmail} autoComplete="email" required />
              <button className="button" type="submit" disabled={busy}>{translate('ส่งลิงก์ยืนยัน')}</button>
            </form>
          </div>
          <div className="panel account-panel">
            <div className="panel-heading"><div><h2>{translate('ความปลอดภัย')}</h2><p>{translate('อัปเดตรหัสผ่านหรือออกจากระบบทุกอุปกรณ์')}</p></div></div>
            <Link to="/change-password" className="button button-outline">{translate('เปลี่ยนรหัสผ่าน')}</Link>
          </div>
          <div className="panel account-panel danger-panel">
            <div className="panel-heading"><div><h2>{translate('ปิดใช้งานบัญชี')}</h2><p>{translate('ยืนยันด้วยรหัสผ่าน บัญชีสามารถเปิดใช้งานใหม่ได้')}</p></div></div>
            <form className="form-stack" onSubmit={(event) => void deactivate(event)}>
              <FormField label={translate('รหัสผ่านปัจจุบัน')} type="password" value={password} onChange={setPassword} autoComplete="current-password" required />
              <button className="button button-danger" type="submit" disabled={busy}>{translate('ปิดใช้งานบัญชี')}</button>
            </form>
          </div>
          <div className="panel account-panel danger-panel">
            <div className="panel-heading"><div><h2>{translate('ลบบัญชีถาวร')}</h2><p>{translate('บัญชีและลิงก์ทั้งหมดจะถูกลบและไม่สามารถกู้คืนได้')}</p></div></div>
            <form className="form-stack" onSubmit={(event) => void deleteAccount(event)}>
              <FormField label={translate('รหัสผ่านปัจจุบัน')} type="password" value={password} onChange={setPassword} autoComplete="current-password" required />
              <FormField label={translate('ยืนยันอีเมล')} type="email" value={confirmEmail} onChange={setConfirmEmail} placeholder={profile.email} required />
              <button className="button button-danger" type="submit" disabled={busy}>{translate('ลบบัญชีถาวร')}</button>
            </form>
          </div>
        </>
      )}
    </section>
  )
}

function ChangePasswordPage() {
  const { request, logout } = useAuth()
  const navigate = useNavigate()
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setBusy(true)
    try {
      await request('/api/users/me/change-password', {
        method: 'POST',
        body: JSON.stringify({ currentPassword, newPassword }),
      })
      await logout()
      navigate('/login?changed=password')
    } catch (changeError) {
      setError(getErrorMessage(changeError))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="narrow-page">
      <PageHeading eyebrow={translate('SECURITY')} title={translate('เปลี่ยนรหัสผ่าน')} description={translate('หลังเปลี่ยนรหัสผ่าน ระบบจะออกจากระบบเพื่อความปลอดภัย')} />
      <div className="panel">
        <form className="form-stack" onSubmit={(event) => void handleSubmit(event)}>
          <FormField label={translate('รหัสผ่านปัจจุบัน')} type="password" value={currentPassword} onChange={setCurrentPassword} autoComplete="current-password" required />
          <FormField
            label={translate('รหัสผ่านใหม่')}
            type="password"
            value={newPassword}
            onChange={setNewPassword}
            autoComplete="new-password"
            minLength={8}
            maxLength={72}
            pattern="(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{8,72}"
            hint={translate('อย่างน้อย 8 ตัว มีตัวพิมพ์เล็ก/ใหญ่ ตัวเลข และอักขระพิเศษ')}
            required
          />
          {error && <Alert kind="error">{error}</Alert>}
          <button className="button button-wide" type="submit" disabled={busy}>{busy ? translate('กำลังเปลี่ยน...') : translate('เปลี่ยนรหัสผ่าน')}</button>
        </form>
      </div>
      <Link to="/profile" className="back-link">{translate('← กลับไปข้อมูลบัญชี')}</Link>
    </section>
  )
}

function FormField({
  label,
  value,
  onChange,
  hint,
  error,
  invalidMessage,
  ...inputProps
}: {
  label: string
  value: string
  onChange: (value: string) => void
  hint?: string
  error?: string
  invalidMessage?: string
} & Omit<React.InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange'>) {
  const fieldId = useId()
  const [showPassword, setShowPassword] = useState(false)
  const isPassword = inputProps.type === 'password'
  const input = (
    <input
      {...inputProps}
      id={fieldId}
      type={isPassword && showPassword ? 'text' : inputProps.type}
      className={`${inputProps.className ?? ''}${isPassword ? ' password-input' : ''}`.trim() || undefined}
      value={value}
      aria-invalid={Boolean(error)}
      aria-describedby={error ? `${fieldId}-error` : undefined}
      onInvalid={(event) => {
        const field = event.currentTarget
        const message = error || invalidMessage || (field.validity.valueMissing
          ? translate('กรุณากรอกข้อมูลในช่องนี้', 'Please fill out this field.')
          : field.type === 'email' && field.validity.typeMismatch
            ? translate('กรุณากรอกอีเมลให้ถูกต้อง เช่น name@example.com', 'Enter a valid email address, such as name@example.com.')
            : field.type === 'url' && field.validity.typeMismatch
              ? translate('กรุณากรอก URL ที่ถูกต้อง โดยขึ้นต้นด้วย https:// หรือ http://', 'Enter a valid URL starting with https:// or http://.')
              : field.validity.tooShort || field.validity.tooLong
                ? translate('ความยาวของข้อมูลไม่อยู่ในช่วงที่กำหนด', 'The value is outside the allowed length.')
                : translate('กรุณาตรวจสอบรูปแบบข้อมูลที่กรอก', 'Please check the format of this value.'))
        field.setCustomValidity(message)
      }}
      onInput={(event) => event.currentTarget.setCustomValidity('')}
      onChange={(event) => onChange(event.target.value)}
    />
  )

  return (
    <div className="form-field">
      <label htmlFor={fieldId}>{label}</label>
      {isPassword ? (
        <div className="form-input-wrap">
          {input}
          <button
            className="password-toggle"
            type="button"
            aria-label={showPassword
              ? translate('ซ่อนรหัสผ่าน', 'Hide password')
              : translate('แสดงรหัสผ่าน', 'Show password')}
            aria-pressed={showPassword}
            aria-controls={fieldId}
            title={showPassword
              ? translate('ซ่อนรหัสผ่าน', 'Hide password')
              : translate('แสดงรหัสผ่าน', 'Show password')}
            onClick={() => setShowPassword((visible) => !visible)}
          >
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6S2 12 2 12Z" />
              <circle cx="12" cy="12" r="3" />
              {showPassword && <path d="m3 3 18 18" />}
            </svg>
          </button>
        </div>
      ) : input}
      {hint && <small>{hint}</small>}
      {error && <small className="field-error" id={`${fieldId}-error`}>{error}</small>}
    </div>
  )
}

function Alert({ kind, children }: PropsWithChildren<{ kind: 'error' | 'success' | 'info' }>) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const messageId = useId()
  const language = getLanguage()
  const title = kind === 'error'
    ? translate('เกิดข้อผิดพลาด', 'Something went wrong')
    : kind === 'success'
      ? translate('ดำเนินการสำเร็จ', 'Success')
      : translate('แจ้งให้ทราบ', 'Notice')

  useEffect(() => {
    const dialog = dialogRef.current
    if (dialog && !dialog.open) dialog.showModal()
    return () => {
      if (dialog?.open) dialog.close()
    }
  }, [])

  return createPortal(
    <dialog
      ref={dialogRef}
      className="alert-dialog"
      lang={language}
      role="alertdialog"
      aria-modal="true"
      aria-labelledby={titleId}
      aria-describedby={messageId}
      onCancel={(event) => {
        event.preventDefault()
        event.currentTarget.close()
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) event.currentTarget.close()
      }}
    >
      <section className={`alert alert-${kind} alert-dialog-card`}>
        <div className="alert-dialog-heading">
          <span className={`alert-dialog-icon alert-dialog-icon-${kind}`} aria-hidden="true">
            {kind === 'success' ? '✓' : kind === 'error' ? '!' : 'i'}
          </span>
          <h2 id={titleId}>{title}</h2>
        </div>
        <div className="alert-dialog-message" id={messageId}>{children}</div>
        <div className="alert-dialog-actions">
          <button
            className="button alert-dialog-button"
            type="button"
            autoFocus
            onClick={() => dialogRef.current?.close()}
          >
            {translate('รับทราบ', 'Got it')}
          </button>
        </div>
      </section>
    </dialog>,
    document.body,
  )
}

function ConfirmDialog({
  message,
  confirmLabel,
  onCancel,
  onConfirm,
  danger = false,
}: {
  message: string
  confirmLabel: string
  onCancel: () => void
  onConfirm: () => void
  danger?: boolean
}) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const messageId = useId()

  useEffect(() => {
    const dialog = dialogRef.current
    if (dialog && !dialog.open) dialog.showModal()
    return () => {
      if (dialog?.open) dialog.close()
    }
  }, [])

  return createPortal(
    <dialog
      ref={dialogRef}
      className="alert-dialog"
      lang={getLanguage()}
      role="alertdialog"
      aria-modal="true"
      aria-labelledby={titleId}
      aria-describedby={messageId}
      onCancel={(event) => {
        event.preventDefault()
        event.currentTarget.close()
        onCancel()
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) {
          event.currentTarget.close()
          onCancel()
        }
      }}
    >
      <section className="alert alert-info alert-dialog-card">
        <div className="alert-dialog-heading">
          <span className="alert-dialog-icon alert-dialog-icon-info" aria-hidden="true">?</span>
          <h2 id={titleId}>{translate('ยืนยันการทำรายการ', 'Confirm action')}</h2>
        </div>
        <div className="alert-dialog-message" id={messageId}>{message}</div>
        <div className="alert-dialog-actions">
          <button
            className="button button-outline alert-dialog-button"
            type="button"
            autoFocus
            onClick={() => {
              dialogRef.current?.close()
              onCancel()
            }}
          >
            {translate('ยกเลิก', 'Cancel')}
          </button>
          <button
            className={`button alert-dialog-button${danger ? ' button-danger' : ''}`}
            type="button"
            onClick={() => {
              dialogRef.current?.close()
              onConfirm()
            }}
          >
            {confirmLabel}
          </button>
        </div>
      </section>
    </dialog>,
    document.body,
  )
}

function PageHeading({
  eyebrow,
  title,
  description,
  action,
}: {
  eyebrow: string
  title: string
  description: string
  action?: React.ReactNode
}) {
  return (
    <div className="page-heading">
      <div><span className="eyebrow">{eyebrow}</span><h1>{title}</h1><p>{description}</p></div>
      {action}
    </div>
  )
}

function StatCard({ label, value, icon }: { label: string; value: string; icon: string }) {
  return <div className="stat-card"><span className="stat-icon">{icon}</span><div><span>{label}</span><strong>{value}</strong></div></div>
}

function EmptyState({
  icon,
  title,
  description,
  action,
}: {
  icon: string
  title: string
  description: string
  action?: React.ReactNode
}) {
  return <div className="empty-state"><span className="empty-icon">{icon}</span><h2>{title}</h2><p>{description}</p>{action}</div>
}

function LoadingState({ text }: { text: string }) {
  return <div className="loading-state"><span className="spinner" />{text}</div>
}

function NotFoundPage() {
  return <EmptyState icon="?" title={translate('ไม่พบหน้านี้')} description={translate('ลิงก์ที่คุณเปิดอาจไม่ถูกต้องหรือถูกย้ายแล้ว')} action={<Link to="/" className="button">{translate('กลับหน้าแรก')}</Link>} />
}

function toDateTimeLocal(value?: string | null) {
  if (!value) return ''
  const date = new Date(value)
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16)
}

function formatDate(value: string) {
  return new Intl.DateTimeFormat(getLanguage() === 'th' ? 'th-TH' : 'en-US', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

async function copyToClipboard(value: string) {
  try {
    await navigator.clipboard.writeText(value)
  } catch {
    window.prompt(translate('คัดลอกลิงก์นี้'), value)
  }
}

export default function App() {
  return <LanguageProvider><ThemeProvider><AuthProvider><AppShell /></AuthProvider></ThemeProvider></LanguageProvider>
}
