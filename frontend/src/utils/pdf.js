// html2pdf pesa ~1 MB: se descarga solo cuando alguien pide un PDF,
// no al abrir el calendario o los reportes.
export async function downloadPdf(element, options) {
  const { default: html2pdf } = await import('html2pdf.js')
  // En modo oscuro el PDF igual debe salir en blanco: mientras se genera, el bloque
  // usa los colores del tema claro.
  const hadLight = element.classList.contains('force-light')
  element.classList.add('force-light')
  try {
    return await html2pdf().set(options).from(element).save()
  } finally {
    if (!hadLight) element.classList.remove('force-light')
  }
}
