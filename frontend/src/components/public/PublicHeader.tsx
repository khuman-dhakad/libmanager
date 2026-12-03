"use client";

import * as React from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { BookOpen, Menu } from "lucide-react";

const NAV_LINKS = [
  { href: "/", label: "Home" },
  { href: "/pricing", label: "Pricing" },
  { href: "/profit-calculator", label: "Profit Calculator" },
  { href: "/compare", label: "Compare" },
  { href: "/blog", label: "Blog & Guides" },
  { href: "/student", label: "Student Portal" },
];

export function PublicHeader() {
  const pathname = usePathname();
  const headerRef = React.useRef<HTMLElement>(null);
  const innerRef = React.useRef<HTMLDivElement>(null);
  const menuRef = React.useRef<HTMLUListElement>(null);
  const [isWide, setIsWide] = React.useState(false);

  React.useEffect(() => {
    if (typeof HTMLElement !== "undefined" && !Object.hasOwn(HTMLElement.prototype, "popover")) {
      void import("@oddbird/popover-polyfill");
    }
  }, []);

  React.useEffect(() => {
    const header = headerRef.current;
    const inner = innerRef.current;
    const menu = menuRef.current;
    if (!header || !inner || !menu) return;

    let lastHeaderWidth = header.clientWidth;

    const syncLayout = (forceMeasure: boolean) => {
      const currentWidth = header.clientWidth;
      if (!forceMeasure && !header.classList.contains("is-wide") && currentWidth <= lastHeaderWidth) {
        lastHeaderWidth = currentWidth;
        return;
      }
      lastHeaderWidth = currentWidth;

      const wasOpen =
        menu.matches(":popover-open") || menu.classList.contains(":popover-open");
      if (wasOpen && typeof menu.hidePopover === "function") {
        try {
          menu.hidePopover();
        } catch {
          // Ignore if already closed
        }
      }

      header.classList.add("is-measuring");
      header.classList.add("is-wide");
      menu.removeAttribute("popover");

      const fitsInline = inner.scrollWidth <= inner.clientWidth;

      if (fitsInline) {
        setIsWide(true);
      } else {
        header.classList.remove("is-wide");
        menu.setAttribute("popover", "auto");
        setIsWide(false);
        if (wasOpen && typeof menu.showPopover === "function") {
          try {
            menu.showPopover();
          } catch {
            // Ignore
          }
        }
      }

      window.requestAnimationFrame(() => {
        header.classList.remove("is-measuring");
      });
    };

    syncLayout(true);

    const observer = new ResizeObserver(() => {
      syncLayout(header.classList.contains("is-wide"));
    });
    observer.observe(header);
    observer.observe(menu);

    return () => {
      observer.disconnect();
    };
  }, []);

  const closeMenuOnNavigate = () => {
    const menu = menuRef.current;
    if (menu && menu.hasAttribute("popover") && typeof menu.hidePopover === "function") {
      try {
        menu.hidePopover();
      } catch {
        // Ignore
      }
    }
  };

  return (
    <header ref={headerRef} className={`site-header${isWide ? " is-wide" : ""}`}>
      <a href="#main-content" className="visually-hidden rounded bg-blue-600 px-3 py-2 text-white">
        Skip to main content
      </a>
      <div ref={innerRef} className="header-inner">
        <Link href="/" className="flex items-center gap-2 text-lg font-bold text-slate-900">
          <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-blue-600 text-white">
            <BookOpen className="h-5 w-5" aria-hidden="true" />
          </span>
          <span>LibManager</span>
        </Link>

        <nav className="flex items-center gap-3" aria-label="Primary">
          <button
            type="button"
            className="menu-button inline-flex min-h-11 items-center gap-2 rounded-lg border border-slate-300 bg-white px-3 text-sm font-medium text-slate-800 hover:bg-slate-50 cursor-pointer"
            {...({
              popovertarget: "public-site-menu",
              popovertargetaction: "toggle",
            } as Record<string, string>)}
            aria-controls="public-site-menu"
          >
            <Menu className="h-4 w-4" aria-hidden="true" />
            <span>Menu</span>
          </button>

          <ul
            ref={menuRef}
            id="public-site-menu"
            className="site-menu"
            {...(!isWide ? ({ popover: "auto" } as Record<string, string>) : {})}
          >
            {NAV_LINKS.map((link) => {
              const isCurrent =
                link.href === "/"
                  ? pathname === "/"
                  : pathname === link.href || pathname.startsWith(`${link.href}/`);
              return (
                <li key={link.href}>
                  <Link
                    href={link.href}
                    aria-current={isCurrent ? "page" : undefined}
                    onClick={closeMenuOnNavigate}
                    className="nav-link inline-flex min-h-10 w-full items-center rounded-lg px-3 py-2 text-sm text-slate-700 hover:bg-slate-100 hover:text-slate-950"
                  >
                    {link.label}
                  </Link>
                </li>
              );
            })}
            <li className="pt-1 lg:pt-0 lg:pl-2">
              <Link
                href="/login"
                onClick={closeMenuOnNavigate}
                className="inline-flex min-h-10 w-full items-center justify-center rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-800 hover:bg-slate-50"
              >
                Owner Login
              </Link>
            </li>
            <li>
              <Link
                href="/login"
                onClick={closeMenuOnNavigate}
                className="inline-flex min-h-10 w-full items-center justify-center rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white hover:bg-blue-700 shadow-xs"
              >
                Start 30-Day Free Trial
              </Link>
            </li>
          </ul>
        </nav>
      </div>
    </header>
  );
}
