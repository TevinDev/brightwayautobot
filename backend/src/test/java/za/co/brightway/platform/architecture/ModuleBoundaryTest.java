package za.co.brightway.platform.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Enforces the modular-monolith boundaries from docs/02-architecture.md:
 * shared depends on nothing; identity is a leaf; tenancy is a leaf;
 * onboarding composes identity + tenancy.
 */
class ModuleBoundaryTest {

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("za.co.brightway.platform");
    }

    @Test
    void sharedMustNotDependOnModules() {
        noClasses().that().resideInAPackage("..platform.shared..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..platform.identity..", "..platform.tenancy..",
                        "..platform.onboarding..", "..platform.branding..", "..platform.site..",
                        "..platform.publishing..", "..platform.billing..", "..platform.shop..",
                        "..platform.enquiries..", "..platform.admin..")
                .check(classes);
    }

    @Test
    void shopMayOnlyDependOnSiteTenancyAndShared() {
        List<String> forbidden = List.of("..platform.identity..", "..platform.onboarding..",
                "..platform.branding..", "..platform.publishing..", "..platform.billing..", "..platform.admin..");
        for (String pkg : forbidden) {
            noClasses().that().resideInAPackage("..platform.shop..")
                    .should().dependOnClassesThat().resideInAPackage(pkg)
                    .check(classes);
        }
    }

    @Test
    void noModuleDependsOnShop() {
        noClasses().that().resideInAnyPackage("..platform.identity..", "..platform.tenancy..",
                        "..platform.onboarding..", "..platform.branding..", "..platform.site..",
                        "..platform.publishing..", "..platform.billing..")
                .should().dependOnClassesThat().resideInAPackage("..platform.shop..")
                .check(classes);
    }

    @Test
    void identityMustNotDependOnOtherModules() {
        noClasses().that().resideInAPackage("..platform.identity..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..platform.tenancy..", "..platform.onboarding..",
                        "..platform.branding..", "..platform.site..")
                .check(classes);
    }

    @Test
    void tenancyMustNotDependOnOtherModules() {
        noClasses().that().resideInAPackage("..platform.tenancy..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..platform.identity..", "..platform.onboarding..",
                        "..platform.branding..", "..platform.site..")
                .check(classes);
    }

    @Test
    void onboardingMayOnlyComposeIdentityAndTenancy() {
        List<String> forbidden = List.of("..platform.site..", "..platform.publishing..",
                "..platform.billing..", "..platform.admin..");
        for (String pkg : forbidden) {
            noClasses().that().resideInAPackage("..platform.onboarding..")
                    .should().dependOnClassesThat().resideInAPackage(pkg)
                    .check(classes);
        }
    }

    @Test
    void siteMayOnlyDependOnTenancyBrandingAndShared() {
        List<String> forbidden = List.of("..platform.identity..", "..platform.onboarding..",
                "..platform.publishing..", "..platform.billing..", "..platform.admin..");
        for (String pkg : forbidden) {
            noClasses().that().resideInAPackage("..platform.site..")
                    .should().dependOnClassesThat().resideInAPackage(pkg)
                    .check(classes);
        }
    }

    @Test
    void publishingMayOnlyDependOnSiteTenancyAndShared() {
        List<String> forbidden = List.of("..platform.identity..", "..platform.onboarding..",
                "..platform.branding..", "..platform.billing..", "..platform.admin..");
        for (String pkg : forbidden) {
            noClasses().that().resideInAPackage("..platform.publishing..")
                    .should().dependOnClassesThat().resideInAPackage(pkg)
                    .check(classes);
        }
    }

    @Test
    void brandingMayOnlyDependOnSharedAndTenancy() {
        List<String> forbidden = List.of("..platform.identity..", "..platform.onboarding..",
                "..platform.site..", "..platform.publishing..", "..platform.billing..",
                "..platform.admin..");
        for (String pkg : forbidden) {
            noClasses().that().resideInAPackage("..platform.branding..")
                    .should().dependOnClassesThat().resideInAPackage(pkg)
                    .check(classes);
        }
    }

    @Test
    void enquiriesMayOnlyDependOnSiteTenancyAndShared() {
        List<String> forbidden = List.of("..platform.identity..", "..platform.onboarding..",
                "..platform.branding..", "..platform.publishing..", "..platform.billing..",
                "..platform.shop..", "..platform.admin..");
        for (String pkg : forbidden) {
            noClasses().that().resideInAPackage("..platform.enquiries..")
                    .should().dependOnClassesThat().resideInAPackage(pkg)
                    .check(classes);
        }
    }

    @Test
    void noModuleDependsOnAdmin() {
        noClasses().that().resideOutsideOfPackage("..platform.admin..")
                .should().dependOnClassesThat().resideInAPackage("..platform.admin..")
                .check(classes);
    }
}
