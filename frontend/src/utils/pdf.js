// html2pdf pesa ~1 MB: se descarga solo cuando alguien pide un PDF,
// no al abrir el calendario o los reportes.
export async function downloadPdf(element, options) {
  const { default: html2pdf } = await import('html2pdf.js')
  return html2pdf().set(options).from(element).save()
}
