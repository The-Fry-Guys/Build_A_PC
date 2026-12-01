import { Redirect, type Href } from 'expo-router';

/** Preserves links to the former active-build route. */
export default function LegacyBuildRedirect() {
  return <Redirect href={'/my-build' as Href} />;
}
