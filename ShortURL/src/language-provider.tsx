import { useEffect, useState, type PropsWithChildren } from 'react'
import { setActiveLanguage, type Language } from './i18n'
import { LanguageContext } from './language-context'

function getStoredLanguage(): Language {
  return typeof localStorage !== 'undefined' && localStorage.getItem('shorturl.language') === 'en'
    ? 'en'
    : 'th'
}

export function LanguageProvider({ children }: PropsWithChildren) {
  const [language, updateLanguage] = useState<Language>(getStoredLanguage)
  const setLanguage = (nextLanguage: Language) => {
    setActiveLanguage(nextLanguage)
    updateLanguage(nextLanguage)
  }

  useEffect(() => {
    localStorage.setItem('shorturl.language', language)
    document.documentElement.lang = language
  }, [language])

  return (
    <LanguageContext.Provider value={{ language, setLanguage }}>
      {children}
    </LanguageContext.Provider>
  )
}
