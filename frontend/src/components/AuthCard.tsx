import Logo from "./Logo";

type AuthCardProps = {
  title: string;
  description?: string;
  children: React.ReactNode;
};

const AuthCard = ({
  title,
  description,
  children
}: AuthCardProps) => {
  return (
    <div className="w-full max-w-md p-6 sm:p-8 bg-white rounded-xl shadow-lg">
        <Logo/>
        <h1 className="text-2xl font-bold">{title}</h1>

      {description && (
        <p className="text-gray-500 text-center mt-2">
          {description}
        </p>
      )}

      {children}
    </div>
  );
};

export default AuthCard;