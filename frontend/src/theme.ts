import { createTheme, type ComboboxItem, type MantineColorsTuple, type OptionsFilter } from '@mantine/core'
import { plain, typedDate } from './format'

/*
 * Visual identity: a calm clinical chart, not a hospital. Eucalyptus green for the chrome and
 * actions, marigold for "waiting for someone" (reviews, approvals, pending fees), a cardio red
 * kept for real alerts, on a cool mist background. One typeface, Atkinson Hyperlegible Next,
 * designed by the Braille Institute for legibility: staff read it on a tablet mid-shift.
 */
const eucalyptus: MantineColorsTuple = [
  '#eaf4f1', '#d5e9e3', '#a9d2c6', '#7bbaa8', '#55a68f', '#3d987f', '#2f8b74', '#2E7466', '#245d52', '#1a463e',
]
const marigold: MantineColorsTuple = [
  '#fff7e3', '#fdecc4', '#f8d78a', '#f2c04c', '#ecac1f', '#e09f12', '#D99A1E', '#b67d0c', '#946505', '#734e00',
]
const cardio: MantineColorsTuple = [
  '#fdeceb', '#f8d6d4', '#eeaaa6', '#e47c76', '#db564f', '#d53f37', '#C2413A', '#ab2f28', '#982821', '#84201a',
]
const slate: MantineColorsTuple = [
  '#f1f4f5', '#e2e7e9', '#c3ccd1', '#a1afb6', '#84969f', '#728790', '#5a707b', '#556a74', '#3c4b53', '#1F2A30',
]

/** The lists to choose from are searched like the rest of the app: without accents and in any order. */
const words: OptionsFilter = ({ options, search }) => {
  const wanted = plain(search).split(/[\s,]+/)
  return (options as ComboboxItem[]).filter((o) => wanted.every((word) => plain(o.label).includes(word)))
}

export const theme = createTheme({
  primaryColor: 'eucalyptus',
  primaryShade: 7,
  colors: { eucalyptus, marigold, cardio, slate },
  fontFamily: '"Atkinson Hyperlegible Next", system-ui, sans-serif',
  headings: {
    fontFamily: '"Atkinson Hyperlegible Next", system-ui, sans-serif',
    fontWeight: '700',
    sizes: {
      h1: { fontSize: '2rem', lineHeight: '1.15' },
      h2: { fontSize: '1.45rem', lineHeight: '1.2' },
      h3: { fontSize: '1.15rem', lineHeight: '1.3' },
    },
  },
  defaultRadius: 'md',
  components: {
    Table: { defaultProps: { verticalSpacing: 7, highlightOnHover: true } },
    Badge: { styles: { root: { textTransform: 'none', fontWeight: 600, letterSpacing: 0 } } },
    Select: { defaultProps: { filter: words } },
    DateInput: { defaultProps: { dateParser: typedDate } },
  },
})
