import { Box } from "@mui/material";

export default function ZoraIcon({ size }: { size: number }) {
  return (
    <Box
      component="img"
      src={`${import.meta.env.BASE_URL}zora-icon.webp`}
      alt="zora-app-icon"
      width={size}
      height={size}
      sx={{ display: "block", flexShrink: 0, borderRadius: "20%" }}
    />
  );
}
