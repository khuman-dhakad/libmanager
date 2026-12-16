"use client";

import * as React from "react";
import { NextIntlClientProvider } from "next-intl";
import en from "./messages/en.json";
import hi from "./messages/hi.json";
import mr from "./messages/mr.json";
import gu from "./messages/gu.json";
import bn from "./messages/bn.json";
import pa from "./messages/pa.json";
import ta from "./messages/ta.json";
import te from "./messages/te.json";
import kn from "./messages/kn.json";

export type SupportedLocale = "en" | "hi" | "mr" | "gu" | "bn" | "pa" | "ta" | "te" | "kn";

export const INDIAN_LANGUAGES: Array<{ code: SupportedLocale; nativeLabel: string; englishName: string }> = [
  { code: "en", nativeLabel: "English", englishName: "English" },
  { code: "hi", nativeLabel: "हिन्दी", englishName: "Hindi" },
  { code: "mr", nativeLabel: "मराठी", englishName: "Marathi" },
  { code: "gu", nativeLabel: "ગુજરાતી", englishName: "Gujarati" },
  { code: "bn", nativeLabel: "বাংলা", englishName: "Bengali" },
  { code: "pa", nativeLabel: "ਪੰਜਾਬੀ", englishName: "Punjabi" },
  { code: "ta", nativeLabel: "தமிழ்", englishName: "Tamil" },
  { code: "te", nativeLabel: "తెలుగు", englishName: "Telugu" },
  { code: "kn", nativeLabel: "ಕನ್ನಡ", englishName: "Kannada" },
];

const MESSAGES: Record<SupportedLocale, typeof en> = {
  en,
  hi,
  mr,
  gu,
  bn,
  pa,
  ta,
  te,
  kn,
};

interface LocaleContextValue {
  locale: SupportedLocale;
  setLocale: (next: SupportedLocale) => void;
}

const LocaleContext = React.createContext<LocaleContextValue>({
  locale: "en",
  setLocale: () => {},
});

const STORAGE_KEY = "libmanager_locale";

export function I18nProvider({ children }: { children: React.ReactNode }) {
  const [locale, setLocaleState] = React.useState<SupportedLocale>("en");

  React.useEffect(() => {
    try {
      const saved = window.localStorage.getItem(STORAGE_KEY) as SupportedLocale | null;
      if (saved && saved in MESSAGES) {
        setLocaleState(saved);
        document.documentElement.lang = saved;
      }
    } catch {
      // Ignore storage access errors in restricted webviews
    }
  }, []);

  const setLocale = React.useCallback((next: SupportedLocale) => {
    setLocaleState(next);
    try {
      window.localStorage.setItem(STORAGE_KEY, next);
    } catch {
      // Ignore storage write errors in restricted webviews
    }
    document.documentElement.lang = next;
  }, []);

  return (
    <LocaleContext.Provider value={{ locale, setLocale }}>
      <NextIntlClientProvider locale={locale} messages={MESSAGES[locale]} timeZone="Asia/Kolkata">
        {children}
      </NextIntlClientProvider>
    </LocaleContext.Provider>
  );
}

export function useAppLocale() {
  return React.useContext(LocaleContext);
}
