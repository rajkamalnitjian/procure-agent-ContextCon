import { Fragment, type ReactNode } from 'react'

/**
 * Renders the small markdown subset the LLM writes (bold, italics, code, headings, lists, paragraphs)
 * as React elements. No HTML is ever injected, so agent or supplier text cannot run script.
 */
export function Markdown({ text, className }: { text: string | null | undefined; className?: string }) {
  if (!text) return null
  const blocks: ReactNode[] = []
  let list: { ordered: boolean; items: ReactNode[] } | null = null
  let para: string[] = []

  const flushPara = () => {
    if (para.length) blocks.push(<p key={blocks.length}>{lines(para)}</p>)
    para = []
  }
  const flushList = () => {
    if (list) {
      const items = list.items.map((it, i) => <li key={i}>{it}</li>)
      blocks.push(list.ordered ? <ol key={blocks.length}>{items}</ol> : <ul key={blocks.length}>{items}</ul>)
    }
    list = null
  }

  for (const raw of text.replace(/\r\n/g, '\n').split('\n')) {
    const line = raw.trimEnd()
    const bullet = /^\s*[-*•]\s+(.*)$/.exec(line)
    const numbered = /^\s*\d+[.)]\s+(.*)$/.exec(line)
    const heading = /^\s*#{1,6}\s+(.*)$/.exec(line)
    if (!line.trim()) {
      flushPara()
      flushList()
    } else if (bullet || numbered) {
      flushPara()
      const ordered = !bullet
      if (!list || list.ordered !== ordered) {
        flushList()
        list = { ordered, items: [] }
      }
      list.items.push(inline((bullet ?? numbered)![1]))
    } else if (heading) {
      flushPara()
      flushList()
      blocks.push(<p key={blocks.length} className="md-h"><strong>{inline(heading[1])}</strong></p>)
    } else {
      flushList()
      para.push(line)
    }
  }
  flushPara()
  flushList()
  return <div className={`md ${className ?? ''}`}>{blocks}</div>
}

/** One-line text (titles, summaries): inline formatting only. */
export function InlineMarkdown({ text }: { text: string | null | undefined }) {
  return text ? <>{inline(text.replace(/^#{1,6}\s+/, ''))}</> : null
}

function lines(ls: string[]): ReactNode {
  return ls.map((l, i) => <Fragment key={i}>{i > 0 && <br />}{inline(l)}</Fragment>)
}

const TOKEN = /(\*\*[^*]+\*\*|__[^_]+__|`[^`]+`|\*[^*\s][^*]*\*|_[^_\s][^_]*_)/g

function inline(s: string): ReactNode {
  return s.split(TOKEN).map((part, i) => {
    if (/^(\*\*|__).+\1$/.test(part)) return <strong key={i}>{part.slice(2, -2)}</strong>
    if (/^`.+`$/.test(part)) return <code key={i}>{part.slice(1, -1)}</code>
    if (/^([*_]).+\1$/.test(part)) return <em key={i}>{part.slice(1, -1)}</em>
    return <Fragment key={i}>{part}</Fragment>
  })
}
