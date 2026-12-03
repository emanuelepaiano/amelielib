import type { ReactNode } from 'react'

/**
 * Icone SVG inline, stile lucide — stessi percorsi del mockup
 * preview/index.html.
 */
function Svg({
  size = 18,
  className,
  strokeWidth = 2,
  children
}: {
  size?: number
  className?: string
  strokeWidth?: number
  children: ReactNode
}) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={strokeWidth}
      strokeLinecap="round"
      strokeLinejoin="round"
      className={className}
      aria-hidden="true"
    >
      {children}
    </svg>
  )
}

type P = { className?: string }

export const IconDashboard = ({ className }: P) => (
  <Svg className={className}>
    <rect x="3" y="3" width="7" height="9" rx="1" />
    <rect x="14" y="3" width="7" height="5" rx="1" />
    <rect x="14" y="12" width="7" height="9" rx="1" />
    <rect x="3" y="16" width="7" height="5" rx="1" />
  </Svg>
)

export const IconBook = ({ className }: P) => (
  <Svg className={className}>
    <path d="M2 4h6a4 4 0 0 1 4 4v12a4 4 0 0 0-4-4H2z" />
    <path d="M22 4h-6a4 4 0 0 0-4 4v12a4 4 0 0 1 4-4h6z" />
  </Svg>
)

export const IconUsers = ({ className }: P) => (
  <Svg className={className}>
    <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
    <circle cx="9" cy="7" r="4" />
    <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
    <path d="M16 3.13a4 4 0 0 1 0 7.75" />
  </Svg>
)

// AM4 (TAM4.4): voce di navigazione "Profilo"
export const IconUser = ({ className }: P) => (
  <Svg className={className}>
    <path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2" />
    <circle cx="12" cy="7" r="4" />
  </Svg>
)

export const IconRepeat = ({ className }: P) => (
  <Svg className={className}>
    <path d="m17 2 4 4-4 4" />
    <path d="M3 11v-1a4 4 0 0 1 4-4h14" />
    <path d="m7 22-4-4 4-4" />
    <path d="M21 13v1a4 4 0 0 1-4 4H3" />
  </Svg>
)

export const IconSearch = ({ className, size = 15 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <circle cx="11" cy="11" r="7" />
    <path d="m21 21-4.3-4.3" />
  </Svg>
)

export const IconPlus = ({ className, size = 14 }: P & { size?: number }) => (
  <Svg className={className} size={size} strokeWidth={2.4}>
    <path d="M12 5v14M5 12h14" />
  </Svg>
)

export const IconPencil = ({ className, size = 13 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <path d="M17 3a2.85 2.85 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z" />
  </Svg>
)

export const IconTrash = ({ className, size = 13 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <path d="M3 6h18" />
    <path d="M8 6V4h8v2" />
    <path d="M19 6l-1 14H6L5 6" />
    <path d="M10 11v6M14 11v6" />
  </Svg>
)

export const IconX = ({ className, size = 15 }: P & { size?: number }) => (
  <Svg className={className} size={size} strokeWidth={2.2}>
    <path d="M18 6 6 18M6 6l12 12" />
  </Svg>
)

export const IconCheck = ({ className, size = 15 }: P & { size?: number }) => (
  <Svg className={className} size={size} strokeWidth={2.4}>
    <path d="M20 6 9 17l-5-5" />
  </Svg>
)

export const IconAlert = ({ className, size = 15 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <path d="m21.73 18-8-14a2 2 0 0 0-3.46 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z" />
    <path d="M12 9v4" />
    <path d="M12 17h.01" />
  </Svg>
)

export const IconInfo = ({ className, size = 15 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <circle cx="12" cy="12" r="10" />
    <path d="M12 16v-4" />
    <path d="M12 8h.01" />
  </Svg>
)

export const IconSettings = ({ className }: P) => (
  <Svg className={className}>
    <path d="M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.18.1a2 2 0 0 1-2 0l-.15-.09a2 2 0 0 0-2.73.73l-.26.46a2 2 0 0 0 .73 2.73l.15.09a2 2 0 0 1 1 1.74v.18a2 2 0 0 0 2 2h.18a2 2 0 0 1 1.73 1l.1.18a2 2 0 0 0 2.73.73l.46-.26a2 2 0 0 0 .73-2.73l-.09-.15a2 2 0 0 1 0-2 2 2 0 0 1 .73-1l.18-.1a2 2 0 0 0 1-1.73V6a2 2 0 0 0-2-2h-.18a2 2 0 0 1-1.73-1l-.1-.18a2 2 0 0 0-2.73-.73l-.46.26a2 2 0 0 0-.73 2.73l.09.15a2 2 0 0 1 0 1.74" />
    <circle cx="12" cy="12" r="3" />
  </Svg>
)

export const IconLibrary = ({ className, size = 19 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20" />
    <path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z" />
  </Svg>
)

export const IconClock = ({ className, size = 15 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <circle cx="12" cy="12" r="10" />
    <path d="M12 6v6l4 2" />
  </Svg>
)

export const IconSun = ({ className, size = 16 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <circle cx="12" cy="12" r="4" />
    <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M4.93 19.07l1.41-1.41M17.66 6.34l1.41-1.41" />
  </Svg>
)

export const IconMoon = ({ className, size = 16 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z" />
  </Svg>
)

// AM7: icona posizione (pin mappa)
export const IconMapPin = ({ className, size = 18 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z" />
    <circle cx="12" cy="10" r="3" />
  </Svg>
)

// AM9: freccia di navigazione (affordance "la card è un link")
export const IconArrowUpRight = ({ className, size = 14 }: P & { size?: number }) => (
  <Svg className={className} size={size} strokeWidth={2.2}>
    <path d="M7 17 17 7" />
    <path d="M8 7h9v9" />
  </Svg>
)

// AM10: export/import CSV
export const IconDownload = ({ className, size = 14 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
    <polyline points="7 10 12 15 17 10" />
    <line x1="12" y1="15" x2="12" y2="3" />
  </Svg>
)

// UX2: voce di navigazione "Guida" (domanda)
export const IconHelp = ({ className }: P) => (
  <Svg className={className}>
    <circle cx="12" cy="12" r="10" />
    <path d="M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3" />
    <path d="M12 17h.01" />
  </Svg>
)

// UX: ESCI come voce di menù nella sidebar (log-out)
export const IconLogout = ({ className }: P) => (
  <Svg className={className}>
    <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
    <polyline points="16 17 21 12 16 7" />
    <line x1="21" y1="12" x2="9" y2="12" />
  </Svg>
)

// AM10: import CSV (upload del file)
export const IconUpload = ({ className, size = 14 }: P & { size?: number }) => (
  <Svg className={className} size={size}>
    <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
    <polyline points="17 8 12 3 7 8" />
    <line x1="12" y1="3" x2="12" y2="15" />
  </Svg>
)

// AG3: assistente AI (bolla di chat)
export const IconChat = ({ className }: P) => (
  <Svg className={className}>
    <path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z" />
  </Svg>
)

// NS3: notifiche email (busta)
export const IconMail = ({ className }: P) => (
  <Svg className={className}>
    <rect x="2" y="4" width="20" height="16" rx="2" />
    <path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7" />
  </Svg>
)

// UX6: tab "Altro" della bottom bar mobile (tre punti)
export const IconMore = ({ className }: P) => (
  <Svg className={className}>
    <circle cx="12" cy="12" r="1" />
    <circle cx="19" cy="12" r="1" />
    <circle cx="5" cy="12" r="1" />
  </Svg>
)

// AG8 (TAG8.3): graffetta per allegare un file alla conversazione
export const IconPaperclip = ({ className, size = 15 }: P & { size?: number }) => (
  <Svg size={size} className={className}>
    <path d="M21.44 11.05l-8.49 8.49a6 6 0 0 1-8.49-8.49l8.49-8.49a4 4 0 0 1 5.66 5.66l-8.49 8.48a2 2 0 0 1-2.83-2.83l7.67-7.67" />
  </Svg>
)

// AG8 (TAG8.3): documento generico (chip degli allegati non immagine)
export const IconFile = ({ className, size = 14 }: P & { size?: number }) => (
  <Svg size={size} className={className}>
    <path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7z" />
    <path d="M14 2v4a2 2 0 0 0 2 2h4" />
  </Svg>
)
