/** Arredonda para cima, como a API: 100,2 m com raio de 100 m não pode aparecer como "100 m". */
export function formatMeters(meters: number): string {
  return `${Math.ceil(meters).toLocaleString('pt-BR')} m`
}
