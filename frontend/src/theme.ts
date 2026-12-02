import { createTheme } from '@mui/material/styles';

export const theme = createTheme({
  palette: {
    primary: {
      main: '#c94735',
      dark: '#a93d30',
      contrastText: '#ffffff',
    },
    background: {
      default: '#f6f5f2',
      paper: '#ffffff',
    },
    text: {
      primary: '#252525',
      secondary: '#687080',
    },
  },
  shape: {
    borderRadius: 8,
  },
  typography: {
    fontFamily: 'Poppins, sans-serif',
  },
  components: {
    MuiButton: {
      defaultProps: {
        disableElevation: true,
      },
      styleOverrides: {
        root: {
          textTransform: 'none',
        },
      },
    },
    MuiIconButton: {
      styleOverrides: {
        root: {
          borderRadius: 8,
          '&.Mui-focusVisible': {
            outline: '2px solid #173d70',
            outlineOffset: 2,
          },
        },
      },
    },
  },
});
