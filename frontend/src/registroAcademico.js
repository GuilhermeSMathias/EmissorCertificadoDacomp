// Marcador de participante externo (F8). Repete RegistroAcademico.EXTERNO do backend:
// ao mudar a regra, mude os dois lugares.
export const RA_EXTERNO = 'EXTERNO';

// Tamanho máximo do RA, contado sem os espaços das bordas (F5a). Repete RegistroAcademico.TAMANHO_MAXIMO
// do backend: ao mudar o limite, mude os dois lugares.
export const RA_MAX = 10;

// Mesma regra do backend: sem diferenciar maiúsculas de minúsculas e sem espaços nas bordas.
export const ehExterno = (ra) => String(ra ?? '').trim().toUpperCase() === RA_EXTERNO;
