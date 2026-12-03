import { Link } from "react-router-dom";
import { PageHeading, Panel } from "../components/ui";
import { apiEnabled } from "../api/config";
export function HelpPage() {
  if (apiEnabled)
    return (
      <Panel title="Tester le parcours coopérative">
        <ol className="help-steps">
          <li>
            L’agriculteur consulte ses <Link to="/vergers">vergers</Link> puis
            dépose une <Link to="/collectes">demande de collecte</Link>.
          </li>
          <li>
            Le responsable collecte approuve la demande dans{" "}
            <Link to="/planification">Planification</Link>, affecte les
            ressources puis confirme le brouillon.
          </li>
          <li>
            Le chef ouvre ses <Link to="/tournees">tournées</Link>, démarre la
            tournée, saisit le total par récolte puis la clôture.
          </li>
          <li>
            Le responsable <Link to="/pressoir">pressoir</Link> réceptionne et
            pèse le lot. La <Link to="/dashboard">vue générale</Link> présente
            les volumes mesurés.
          </li>
        </ol>
        <p>
          Changez de compte entre les étapes. Une actualisation demande une
          nouvelle connexion.
        </p>
      </Panel>
    );
  return (
    <>
      <PageHeading
        title="Bienvenue dans votre espace"
        description="Quelques repères pour explorer OliveConnect."
      />
      <Panel title="Prise en main">
        <ol className="help-steps">
          <li>
            Consultez les indicateurs fictifs dans la{" "}
            <Link to="/dashboard">vue générale</Link>.
          </li>
          <li>
            Explorez les <Link to="/vergers">vergers</Link> et recherchez une{" "}
            <Link to="/collectes">collecte</Link>.
          </li>
          <li>
            Utilisez « État de l’interface » pour découvrir les écrans de
            chargement, d’erreur ou sans données.
          </li>
          <li>Sur téléphone, ouvrez le menu en haut pour changer de module.</li>
        </ol>
        <p className="card-body">
          Jour 5 : en mode API, la connexion, les vergers et les demandes de
          collecte (création, liste paginée, détail, historique et annulation)
          utilisent le serveur Spring Boot et MongoDB. En démonstration
          (/demo/collectes), vous pouvez ajouter des exemples locaux en mémoire,
          perdus en quittant cet espace ou en rechargeant la page.
        </p>
      </Panel>
    </>
  );
}
