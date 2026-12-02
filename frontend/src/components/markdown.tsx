import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import type { Components } from 'react-markdown'
import { cn } from '../lib/cn'

/**
 * AG7 (TAG7.1): rendering markdown (GFM) delle risposte dell'assistente.
 * Stile "ChatGPT": tabelle con bordi e righe a strisce, header con sfondo,
 * blocchi di codice monospace su sfondo tenue, elenchi e grassetto.
 * L'HTML grezzo NON viene renderizzato: react-markdown lo escapa di
 * default (nessun XSS). Gli emoji sono testo e si mostrano naturalmente.
 */
const components: Components = {
  table: ({ node, ...props }) => (
    <div className="my-2 overflow-x-auto">
      <table className="w-full border-collapse text-[13px]" {...props} />
    </div>
  ),
  th: ({ node, ...props }) => (
    <th
      className="border border-line bg-thead px-2.5 py-1.5 text-left text-[12px] font-semibold text-muted"
      {...props}
    />
  ),
  td: ({ node, ...props }) => <td className="border border-line px-2.5 py-1.5" {...props} />,
  tr: ({ node, ...props }) => <tr className="even:bg-row-hover" {...props} />,
  pre: ({ node, ...props }) => (
    <pre className="my-2 overflow-x-auto rounded-lg bg-muted px-3 py-2" {...props} />
  ),
  code: ({ node, className, children, ...props }) => {
    // Blocco di codice: ha una classe `language-*` o contiene a capo;
    // altrimenti è codice inline.
    const isBlock = /language-/.test(className ?? '') || String(children).includes('\n')
    return isBlock ? (
      <code className="font-mono text-[12.5px]" {...props}>
        {children}
      </code>
    ) : (
      <code className="rounded bg-muted px-1 py-0.5 font-mono text-[12.5px]" {...props}>
        {children}
      </code>
    )
  },
  p: ({ node, ...props }) => <p className="my-1.5" {...props} />,
  ul: ({ node, ...props }) => <ul className="my-1.5 list-disc pl-5" {...props} />,
  ol: ({ node, ...props }) => <ol className="my-1.5 list-decimal pl-5" {...props} />,
  li: ({ node, ...props }) => <li className="my-0.5" {...props} />,
  h1: ({ node, ...props }) => <h1 className="mb-1 mt-2 text-[15px] font-semibold" {...props} />,
  h2: ({ node, ...props }) => <h2 className="mb-1 mt-2 text-[14px] font-semibold" {...props} />,
  h3: ({ node, ...props }) => <h3 className="mb-1 mt-1.5 text-[13.5px] font-semibold" {...props} />,
  a: ({ node, ...props }) => <a className="text-primary underline" {...props} />,
  blockquote: ({ node, ...props }) => (
    <blockquote className="my-1.5 border-l-2 border-line pl-3 text-muted" {...props} />
  ),
  hr: ({ node, ...props }) => <hr className="my-2 border-line" {...props} />
}

/**
 * Renderizza `content` come markdown GFM. Usato solo per i messaggi
 * dell'assistente (i messaggi utente restano testo semplice).
 */
export function Markdown({ content, className }: { content: string; className?: string }) {
  return (
    <div className={cn('text-[13.5px] leading-relaxed', className)}>
      <ReactMarkdown remarkPlugins={[remarkGfm]} components={components}>
        {content}
      </ReactMarkdown>
    </div>
  )
}
