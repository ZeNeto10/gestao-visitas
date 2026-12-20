/** Como seguir quando o mapa não carrega. */
export function withoutMap(editable: boolean): string {
  return editable
    ? 'Você pode continuar pelos campos.'
    : 'As informações dele também estão no texto.'
}
