import type { Metadata,Viewport } from "next";
import "./globals.css";
export const metadata:Metadata={
  title:"求职",
  description:"把岗位比较、求职材料与每一次沟通放在一起。",
  manifest:"/manifest.webmanifest",
  appleWebApp:{capable:true,title:"求职",statusBarStyle:"default"},
  robots:{index:false,follow:false,nocache:true},
  referrer:'no-referrer',
  icons:{icon:'/favicon.svg',apple:'/icon-180.png'}
};
export const viewport:Viewport={width:'device-width',initialScale:1,viewportFit:'cover',themeColor:'#f5f6f8'};
export default function RootLayout({children}:Readonly<{children:React.ReactNode}>){return <html lang="zh-CN"><body>{children}</body></html>}
