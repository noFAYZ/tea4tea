import Image from 'next/image'
import Link from 'next/link'
import logo from './logo.png'

export default function Brand({ href = '/' }: { href?: string }) {
  return (
    <Link href={href} className="brand" aria-label="tea4tea home">
      <Image src={logo} alt="" height={36} priority />
      <span>tea<b>4</b>tea</span>
    </Link>
  )
}

export function Avatar({ user, size = 40 }: { user: { name: string; picture: string }; size?: number }) {
  const style = { width: size, height: size, fontSize: size * 0.42 }
  return user.picture
    ? <img className="avatar" src={user.picture} alt="" referrerPolicy="no-referrer" style={style} />
    : <span className="avatar" aria-hidden="true" style={style}>{user.name[0]?.toUpperCase()}</span>
}
