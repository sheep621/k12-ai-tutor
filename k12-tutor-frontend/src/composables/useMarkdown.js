/**
 * markdown 渲染工具
 * - markdown-it + highlight.js 代码高亮
 * - 全站统一使用 renderMd(text) 返回 HTML 字符串
 */
import MarkdownIt from 'markdown-it'
import hljs from 'highlight.js'
import 'highlight.js/styles/atom-one-dark.css'

const md = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true,
  highlight(str, lang) {
    if (lang && hljs.getLanguage(lang)) {
      try {
        return `<pre><code class="hljs">${hljs.highlight(str, { language: lang }).value}</code></pre>`
      } catch (e) { /* 高亮失败降级为纯文本 */ }
    }
    return `<pre><code class="hljs">${md.utils.escapeHtml(str)}</code></pre>`
  }
})

/** 渲染 markdown 为 HTML */
export function renderMd(text) {
  return md.render(String(text || ''))
}
